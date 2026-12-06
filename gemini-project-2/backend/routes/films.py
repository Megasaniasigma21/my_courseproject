"""Представление общего каталога для действующих экранов Android."""

from typing import Literal
from urllib.parse import urljoin, urlsplit

from fastapi import APIRouter, Depends, HTTPException, Query, Request
from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from auth.dependencies import get_current_uid
from backend.database import get_db
from backend.models import Category, Episode, Movie

router = APIRouter(tags=["Android catalogue"], dependencies=[Depends(get_current_uid)])

# Атрибуция двух демонстрационных роликов из прежней версии приложения.
DEMO_CREDITS = {
    "RVR001": ("Cpinto23", "CC BY-SA 4.0", "https://commons.wikimedia.org/wiki/File:Beaverhead-River-Drone-Shot.webm"),
    "RVR002": ("Karli Melder (KarliCartoons/Ninoru)", "CC BY 3.0", "https://commons.wikimedia.org/wiki/File:Karli_Melder_-_River_Adventure_(2014).webm"),
}


def media_url(request: Request, path: str | None) -> str:
    if not path:
        return ""
    if path.startswith("../IMAGES/"):
        path = "/images/" + path.removeprefix("../IMAGES/")
    return urljoin(str(request.base_url), path)


def serialize(movie: Movie, request: Request, categories: dict[int, str], episode: Episode | None = None) -> dict:
    video = "" if movie.is_series else movie.movie_page_url
    if episode is not None:
        video = episode.video_url
    if video and not urlsplit(video).netloc and video.startswith("/media/video/"):
        video = "/movie/video/" + video.removeprefix("/media/video/")
    creator, license_name, source = DEMO_CREDITS.get(movie.pnr, ("", "", ""))
    return {
        "id": movie.id,
        "pnr": movie.pnr,
        "title": movie.title,
        "description": movie.plot or movie.description or "",
        "year": movie.year or 0,
        "genre": " · ".join(categories[c] for c in movie.parsed_category_ids if c in categories),
        "duration": (episode.duration if episode else movie.duration) or "",
        "rating": movie.rating or 0,
        "posterUrl": media_url(request, movie.poster_url),
        "videoUrl": media_url(request, video),
        "creator": creator,
        "license": license_name,
        "sourceUrl": source,
        "season": episode.season if episode else None,
        "episode": episode.episode if episode else None,
        "episodeTitle": episode.title if episode else None,
    }


def category_names(db: Session) -> dict[int, str]:
    return dict(db.execute(select(Category.id, Category.name)).all())


@router.get("/films")
def films(request: Request, db: Session = Depends(get_db),
          section: Literal["films", "series"] | None = None):
    query = select(Movie).order_by(Movie.id)
    if section is not None:
        query = query.where(Movie.is_series == (section == "series"))
    if section != "films":
        query = query.options(selectinload(Movie.episodes))
    names = category_names(db)
    return [
        serialize(movie, request, names, episode)
        for movie in db.scalars(query)
        for episode in ((movie.episodes or [None]) if movie.is_series else [None])
    ]


@router.get("/films/{film_id}")
def film(film_id: int, request: Request, db: Session = Depends(get_db),
         season: int | None = Query(None, ge=1), episode: int | None = Query(None, ge=1)):
    movie = db.get(Movie, film_id)
    if movie is None:
        raise HTTPException(404, "Фильм не найден")
    if (season is None) != (episode is None):
        raise HTTPException(400, "Укажите сезон и номер серии")
    selected = None
    if season is not None:
        selected = db.scalar(select(Episode).where(
            Episode.movie_id == film_id, Episode.season == season, Episode.episode == episode,
        ))
        if selected is None or not movie.is_series:
            raise HTTPException(404, "Серия не найдена")
    return serialize(movie, request, category_names(db), selected)
