"""Проверка общего каталога и сессий сайта и Android."""

import sqlite3

from fastapi.testclient import TestClient

from auth.config import get_settings
from backend.config import settings
from backend.database import SessionLocal
from backend.main import app
from backend.models import Episode, Movie
from db.legacy_catalog import import_catalog


def create_legacy_catalog(path):
    with sqlite3.connect(path) as db:
        db.executescript("""
            CREATE TABLE categories(id INTEGER PRIMARY KEY, name TEXT, slug TEXT);
            CREATE TABLE movies(
                id INTEGER PRIMARY KEY, pnr TEXT, title TEXT, duration TEXT, category_ids TEXT,
                poster_url TEXT, movie_page_url TEXT
            );
            INSERT INTO categories VALUES (2, 'Сериалы', 'series');
            INSERT INTO movies VALUES
                (1200, 'TST042', 'Фильм', '2 мин', '', '/media/posters/test.jpg', '/media/video/test.webm'),
                (1201, 'TST043', 'Сериал - сезон 1, серия 1', '45 мин', '2', '', '/movie/video/TST043_s01e01.mp4'),
                (1202, 'TST044', 'Сериал - сезон 1, серия 2', '44 мин', '2', '', '/movie/video/TST043_s01e02.mp4');
        """)


def test_legacy_catalog_import_keeps_source_and_uses_site_schema(tmp_path, monkeypatch):
    from sqlalchemy import create_engine
    from sqlalchemy.orm import sessionmaker
    from backend import database
    from db import legacy_catalog

    source = tmp_path / "old.db"
    create_legacy_catalog(source)
    original = source.read_bytes()
    target = tmp_path / "cinema.db"
    engine = create_engine(f"sqlite:///{target.as_posix()}")
    sessions = sessionmaker(bind=engine)
    monkeypatch.setattr(settings, "DB_PATH", target)
    monkeypatch.setattr(database, "engine", engine)
    monkeypatch.setattr(database, "SessionLocal", sessions)
    monkeypatch.setattr(legacy_catalog, "SessionLocal", sessions)
    try:
        assert import_catalog(source) == (2, 2)
        assert source.read_bytes() == original
        with sessions() as db:
            assert db.get(Movie, 1200).movie_page_url == "/movie/video/test.webm"
            assert db.get(Movie, 1200).duration_sec == 120
            series = db.get(Movie, 1201)
            assert series.title == "Сериал" and series.is_series
            assert [(ep.season, ep.episode) for ep in series.episodes] == [(1, 1), (1, 2)]
            assert db.get(Movie, 1202) is None
    finally:
        engine.dispose()


def test_site_and_android_sign_in_to_same_account_and_open_media():
    username = "SharedAccount"
    login = {"username": username, "password": "a-reliable-test-password"}
    with TestClient(app, base_url="http://127.0.0.1:8080") as browser, TestClient(
        app, base_url="http://127.0.0.1:8000"
    ) as android:
        assert settings.DB_PATH == get_settings().MOVIES_DB_PATH
        assert browser.get("/api/v1/movies").status_code == 200
        assert android.get("/api/films?section=films").status_code == 401
        assert browser.post("/api/v1/categories", json={"name": "Blocked"}).status_code == 401
        assert browser.post("/auth/registration", json=login, headers={"Origin": str(browser.base_url)}).status_code == 200

        for client in (browser, android):
            response = client.post("/auth/login", json=login)
            assert response.status_code == 200
            assert response.json()["username"] == username
            assert "access_token" in client.cookies and "refresh_token" in client.cookies

        assert browser.get("/auth/me").json()["username"] == android.get("/api/mobile/profile").json()["name"]
        assert browser.get("/api/mobile/profile").json()["id"] == android.get("/api/mobile/profile").json()["id"]
        assert android.post("/api/v1/categories", json={"name": "Blocked"}).status_code == 403
        assert browser.get("/auth/check").status_code == 200

        path = settings.MEDIA_DIR / "video" / "shared.webm"
        path.parent.mkdir(exist_ok=True)
        path.write_bytes(b"0123456789")
        with SessionLocal.begin() as db:
            series = Movie(
                pnr="TST001", title="Shared", description="", duration="10 мин", quality="HD",
                poster_url="", movie_page_url="", banner="", mobile_poster="", is_series=True,
                episodes=[Episode(season=1, episode=1, video_url="/movie/video/shared.webm")],
            )
            db.add(series)
            db.flush()
            movie_id = series.id

        first = browser.get("/api/v1/movies/TST001").json()["episodes"][0]
        second = android.get("/api/films?section=series").json()[0]
        assert (first["season"], first["episode"]) == (second["season"], second["episode"]) == (1, 1)
        assert (first["movie_id"], second["id"]) == (movie_id, movie_id)
        assert android.get("/api/films?section=films").json() == []
        assert android.get(f"/api/films/{movie_id}?season=1&episode=1").json() == second
        assert android.get(f"/api/films/{movie_id}?season=1&episode=2").status_code == 404

        progress = {"movie_id": movie_id, "season": 1, "episode": 1, "position": 60}
        assert browser.post("/api/user/progress", json=progress).status_code == 200
        assert android.get(f"/api/user/progress/{movie_id}?season=1&episode=1").json()["position"] == 60

        video = second["videoUrl"]
        assert android.head(video).headers["content-length"] == "10"
        partial = android.get(video, headers={"Range": "bytes=2-5"})
        assert (partial.status_code, partial.content) == (206, b"2345")
        assert android.get("/media/video/shared.webm").status_code == 404
        assert android.get(video, headers={"Range": "bytes=50-60"}).status_code == 416

        refresh_before = android.cookies["refresh_token"]
        android.cookies.delete("access_token")
        assert android.get("/api/mobile/profile").status_code == 401
        assert android.post("/auth/refresh").status_code == 200
        assert android.cookies["refresh_token"] != refresh_before
        assert android.get("/api/mobile/profile").status_code == 200

        assert browser.post("/auth/logout-all").status_code == 200
        assert android.get(video).status_code == 401
        assert android.post("/auth/refresh").status_code == 401
