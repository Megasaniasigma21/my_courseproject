"""Импорт старого каталога Android в отдельную базу с общей схемой."""

import argparse
import re
import sqlite3
from collections import defaultdict
from contextlib import closing
from pathlib import Path
from urllib.parse import urlsplit

from sqlalchemy import select

from backend.config import BASE_DIR, settings
from backend.database import SessionLocal, init_db
from backend.models import Category, Episode, Movie
from backend.utils.category_parser import is_popular_category, parse_category_ids

EPISODE_FILE = re.compile(r"(?P<series>.+)_s(?P<season>[0-9]+)e(?P<episode>[0-9]+)\.[^.]+", re.I)
EPISODE_TITLE = re.compile(r"\s*[-–—]\s*сезон\s+[0-9]+\s*,\s*серия\s+[0-9]+\s*$", re.I)


def video_path(path: str) -> str:
    if path.startswith("/media/video/"):
        return "/movie/video/" + path.removeprefix("/media/video/")
    return path


def as_movie(row: dict, series: bool = False) -> Movie:
    banner = row.get("banner") or row.get("banner_desktop_url") or ""
    mobile = row.get("mobile_poster") or row.get("banner_mobile_url") or row.get("poster_url") or ""
    classic_popular = row.get("is_new_and_popular") or row.get("is_new_popular")
    category_tag = row.get("category_tag")
    if not category_tag:
        popular = classic_popular or row.get("is_popular")
        new = classic_popular or row.get("is_new")
        category_tag = "new_popular" if popular and new else "popular" if popular else "new" if new else "none"

    movie = Movie(
        id=row["id"], pnr=row["pnr"], title=EPISODE_TITLE.sub("", row["title"]) if series else row["title"],
        description=row.get("description") or "", plot=row.get("plot"),
        duration=row.get("duration") or "", quality=row.get("quality") or "",
        poster_url=row.get("poster_url") or "", banner=banner, mobile_poster=mobile,
        logo_url=row.get("logo_url"), trailer=row.get("trailer") or row.get("trailer_url"),
        movie_page_url=video_path(row.get("movie_page_url") or ""), is_series=series,
        is_hero_banner=bool(row.get("is_hero_banner")), category_tag=category_tag,
        category_ids=row.get("category_ids") or "", rating=row.get("rating"), year=row.get("year"),
        imdb_id=row.get("imdb_id"), rating_updated_at=row.get("rating_updated_at"),
        rating_manual=bool(row.get("rating_manual")), rating_last_error=row.get("rating_last_error"),
    )
    if row.get("duration_sec") is not None:
        movie.duration_sec = row["duration_sec"]
    return movie


def import_catalog(source: Path) -> tuple[int, int]:
    source = source.resolve(strict=True)
    if source == settings.DB_PATH or (settings.DB_PATH.exists() and source.samefile(settings.DB_PATH)):
        raise ValueError("Исходная и целевая базы должны быть разными файлами.")
    with closing(sqlite3.connect(source.as_uri() + "?mode=ro", uri=True)) as old_db:
        old_db.row_factory = sqlite3.Row
        categories = [dict(row) for row in old_db.execute("SELECT * FROM categories ORDER BY id")]
        rows = [dict(row) for row in old_db.execute("SELECT * FROM movies ORDER BY id")]
        if old_db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='episodes'").fetchone():
            raise ValueError("Источник уже использует новую схему. Для него настройте MOVIES_DB_PATH.")

    series_id = next((row["id"] for row in categories if row["slug"] == "series"), None)
    standalone = []
    grouped = defaultdict(list)
    for row in rows:
        path = urlsplit(row.get("movie_page_url") or "").path
        match = EPISODE_FILE.fullmatch(Path(path).name)
        is_series = series_id in parse_category_ids(row.get("category_ids"))
        if match and is_series and int(match["season"]) >= 1 and int(match["episode"]) >= 1:
            grouped[match["series"].casefold()].append((int(match["season"]), int(match["episode"]), row))
        else:
            standalone.append(as_movie(row, series=is_series))

    init_db()
    with SessionLocal.begin() as db:
        if db.scalar(select(Movie.id).limit(1)) is not None:
            raise ValueError("Общий каталог уже содержит фильмы. Импорт допускается только в пустой каталог.")
        for row in categories:
            if row["id"] == 0 or is_popular_category(row["name"]) or is_popular_category(row.get("slug")):
                continue
            db.merge(Category(
                id=row["id"], name=row["name"], slug=row.get("slug"),
                icon_path=row.get("icon_path") or row.get("icon_url"),
            ))
        db.add_all(standalone)
        episode_count = 0
        for entries in grouped.values():
            entries.sort(key=lambda entry: (entry[0], entry[1]))
            movie = as_movie(entries[0][2], series=True)
            episode_count += len(entries)
            movie.episodes = [
                Episode(id=row["id"], season=season, episode=number, duration=row.get("duration") or "",
                        quality=row.get("quality") or "", video_url=video_path(row["movie_page_url"]))
                for season, number, row in entries
            ]
            db.add(movie)
    return len(standalone) + len(grouped), episode_count


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, nargs="?", default=BASE_DIR / "data" / "cinema.db")
    try:
        count, episodes = import_catalog(parser.parse_args().source)
    except (OSError, sqlite3.Error, ValueError) as error:
        parser.exit(1, f"{error}\n")
    print(f"Импортировано карточек: {count}, эпизодов: {episodes}")
