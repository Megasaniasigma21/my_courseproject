"""Терминальный каталог Bochflix. Запуск: python movie_catalog.py [--project ПУТЬ]."""

import argparse
import shutil
import sqlite3
import subprocess
import sys
from contextlib import ExitStack, closing
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from backend.config import settings
from backend.database import init_db
from backend.utils.pnr import generate_pnr
from backend.utils.video_meta import extract_video_metadata
from db.migrate_duration_sec import parse_duration_to_sec


def connect(mode):
    uri = settings.DB_PATH.as_uri() + "?mode=" + mode
    db = sqlite3.connect(uri, uri=True, timeout=10)
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA foreign_keys = ON")
    return db


def ask_file(label, extensions):
    while True:
        raw = input(f"Путь до {label} ({', '.join(extensions)}): ").strip()
        if len(raw) >= 2 and raw[0] == raw[-1] and raw[0] in ("'", '"'):
            raw = raw[1:-1]
        path = Path(raw).expanduser()
        if not path.is_file():
            print("Файл не найден. Проверьте путь.")
        elif path.suffix.lower() not in extensions:
            print("Неподдерживаемое расширение. Выберите другой файл.")
        elif not path.stat().st_size:
            print("Файл пуст. Выберите другой файл.")
        else:
            return path


def ask_text(label, default=""):
    while True:
        hint = f" [{default}]" if default else ""
        value = input(f"{label}{hint}: ").strip() or default
        if value:
            return value
        print("Введите значение.")


def category_list(db):
    return {str(c["id"]): c["name"] for c in db.execute(
        "SELECT id, name FROM categories WHERE id <> 0 ORDER BY id"
    )}


def select_categories(db):
    options = category_list(db)
    if not options:
        return ""
    print("Категории:", ", ".join(f"{key} — {name}" for key, name in options.items()))
    default = next((k for k, name in options.items() if name == "Фильмы"), next(iter(options)))
    while True:
        raw = ask_text("Номера категорий через запятую", default)
        ids = dict.fromkeys(part.strip() for part in raw.split(","))
        if ids.keys() <= options.keys():
            return ",".join(ids)
        print("Введите номера из списка.")


def save_movie(db, media, sources, details, generate_pnr):
    banner, poster, video = sources
    for _ in range(100):
        pnr = generate_pnr()
        paths = [
            Path("banners") / f"{pnr}_desktop{banner.suffix.lower()}",
            Path("posters") / f"{pnr}_poster{poster.suffix.lower()}",
            Path("video") / f"{pnr}{video.suffix.lower()}",
        ]
        if db.execute("SELECT 1 FROM movies WHERE pnr = ?", (pnr,)).fetchone():
            continue
        # Регистрируем только созданные нами файлы. Режим xb защищает от перезаписи.
        with ExitStack() as cleanup:
            try:
                for src, rel in zip(sources, paths):
                    dest = media / rel
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    with src.open("rb") as infile, dest.open("xb") as outfile:
                        cleanup.callback(dest.unlink, missing_ok=True)
                        shutil.copyfileobj(infile, outfile, 1024 * 1024)
            except FileExistsError:
                continue

            banner_url, poster_url = ("/media/" + path.as_posix() for path in paths[:2])
            video_url = "/movie/" + paths[2].as_posix()
            # Открываем транзакцию записи только после копирования большого видео.
            with db:
                db.execute("""
                    INSERT INTO movies (
                        pnr, title, description, duration, quality, category_ids, duration_sec,
                        banner, poster_url, mobile_poster, movie_page_url,
                        banner_desktop_url, banner_mobile_url, is_hero_banner,
                        is_series, category_tag, rating_manual
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 'none', 0)
                """, (pnr, *details, banner_url, poster_url, poster_url, video_url,
                      banner_url, poster_url))
            cleanup.pop_all()
            return pnr
    raise ValueError("Не удалось подобрать свободный код фильма.")


def add_movie():
    images = (".jpg", ".jpeg", ".png", ".webp")
    banner = ask_file("баннера", images)
    poster = ask_file("постера", images)
    video = ask_file("видео", (".mp4", ".webm"))
    title = ask_text("Название фильма", video.stem)
    description = input("Описание (Enter — пропустить): ").strip()
    meta = extract_video_metadata(video)
    duration = ask_text("Длительность", meta["duration_formatted"] if meta["duration_seconds"] > 0 else "")
    quality = ask_text("Качество", meta["quality_label"] if meta["backend"] != "fallback" else "")
    with closing(connect("rw")) as db:
        categories = select_categories(db)
        print("Копирование файлов…")
        pnr = save_movie(db, settings.MEDIA_DIR, (banner, poster, video),
                         (title, description, duration, quality, categories, parse_duration_to_sec(duration)),
                         generate_pnr)
    print(f"Добавлен фильм «{title}». Код PNR: {pnr}")


def search_movies():
    query = ask_text("Название, часть названия, ID или код PNR")
    with closing(connect("ro")) as db:
        db.create_function("casefold", 1, str.casefold)
        categories = category_list(db)
        rows = db.execute("""
            SELECT * FROM movies WHERE instr(casefold(title), ?) > 0
                OR pnr = ? COLLATE NOCASE OR CAST(id AS TEXT) = ?
            ORDER BY casefold(title), id
        """, (query.casefold(), query, query))
        count = 0
        for row in rows:
            count += 1
            ids = (row["category_ids"] or "").split(",")
            names = ", ".join(categories.get(i.strip(), i.strip()) for i in ids if i.strip())
            print(f"\n{row['title']}  |  ID {row['id']}  |  PNR {row['pnr']}")
            print(f"Категории: {names or '—'}")
            for label, key in (
                ("Описание", "description"), ("Длительность", "duration"), ("Качество", "quality"),
                ("Год", "year"), ("Рейтинг", "rating"),
                ("Баннер", "banner"), ("Постер", "poster_url"), ("Мобильный постер", "mobile_poster"),
                ("Видео", "movie_page_url"), ("Трейлер", "trailer"),
            ):
                if row[key] is not None and row[key] != "":
                    print(f"{label}: {row[key]}")
        print(f"\nНайдено фильмов: {count}." if count else "Фильмы не найдены.")


def main():
    parser = argparse.ArgumentParser(description="Добавление и поиск фильмов Bochflix")
    parser.add_argument("--project", type=Path, help="Папка проекта или gemini-project-2")
    project = parser.parse_args().project
    if project is not None:
        script = next((p for p in (project / "movie_catalog.py", project / "gemini-project-2" / "movie_catalog.py")
                       if p.is_file()), None)
        if script is None:
            parser.error("В указанном проекте не найден movie_catalog.py")
        if script.resolve() != Path(__file__).resolve():
            raise SystemExit(subprocess.call([sys.executable, str(script.resolve())], cwd=script.resolve().parent))
    init_db()
    print(f"Каталог: {settings.DB_PATH}")
    while True:
        print("\n1 — Добавить фильм\n2 — Найти фильм\n0 — Выход")
        choice = input("Выбор: ").strip()
        try:
            if choice == "1":
                add_movie()
            elif choice == "2":
                search_movies()
            elif choice == "0":
                return
            else:
                print("Введите 1, 2 или 0.")
        except (OSError, sqlite3.Error, ValueError, ImportError) as exc:
            print(f"Не удалось выполнить операцию: {exc}")


if __name__ == "__main__":
    try:
        main()
    except (EOFError, KeyboardInterrupt):
        print("\nВыход.")
    except (OSError, ValueError) as exc:
        sys.exit(str(exc))
