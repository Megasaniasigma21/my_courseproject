"""
Модуль настроек приложения (FastAPI, SQLite, CORS, пути).
Поддерживает переопределение через переменные окружения и .env файл.
"""

from pathlib import Path
from typing import List
from pydantic import AliasChoices, Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict
from sqlalchemy.engine import URL, make_url

BASE_DIR = Path(__file__).resolve().parent.parent


class Settings(BaseSettings):
    """Конфигурационные параметры кинохостинга."""

    APP_NAME: str = "Bochflix Cinema Backend API"
    VERSION: str = "1.1.2"
    DEBUG: bool = True

    # Сервер (0.0.0.0 позволяет слушать как localhost, так и локальную сеть Wi-Fi)
    HOST: str = "0.0.0.0"
    PORT: int = 8000

    # Пути к БД и медиа
    DB_PATH: Path = Field(BASE_DIR / "data" / "shared" / "cinema.db", validation_alias=AliasChoices("MOVIES_DB_PATH", "DB_PATH"))
    DATABASE_URL: str = ""
    MEDIA_DIR: Path = BASE_DIR / "media"
    SITE_FRONTEND_DIR: Path = BASE_DIR / "front-end"

    # Настройки автообновления рейтингов через OMDb API (IMDb)
    OMDB_API_KEY: str = ""
    OMDB_API_URL: str = "https://www.omdbapi.com/"
    RATING_SYNC_ENABLED: bool = True
    RATING_SYNC_INTERVAL_HOURS: float = 24.0
    RATING_HTTP_TIMEOUT_SECONDS: float = 10.0

    # CORS: явный список разрешённых origin фронтенда (без '*' и 'null')
    CORS_ORIGINS: List[str] = [
        "http://localhost",
        "http://localhost:3000",
        "http://localhost:5173",
        "http://localhost:5500",
        "http://localhost:8000",
        "http://localhost:8080",
        "http://127.0.0.1",
        "http://127.0.0.1:3000",
        "http://127.0.0.1:5173",
        "http://127.0.0.1:5500",
        "http://127.0.0.1:8000",
        "http://127.0.0.1:8080",
        "http://192.168.0.66:8080",
    ]

    model_config = SettingsConfigDict(
        env_file=str(BASE_DIR / ".env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    @field_validator("DB_PATH", "MEDIA_DIR", "SITE_FRONTEND_DIR")
    @classmethod
    def resolve_project_path(cls, path: Path) -> Path:
        return (BASE_DIR / path.expanduser()).resolve()

    def model_post_init(self, __context) -> None:
        if self.DATABASE_URL:
            url = make_url(self.DATABASE_URL)
            if url.get_backend_name() != "sqlite" or not url.database or self.resolve_project_path(Path(url.database)) != self.DB_PATH:
                raise ValueError("DATABASE_URL и MOVIES_DB_PATH должны указывать на один файл SQLite")
        self.DATABASE_URL = URL.create("sqlite", database=str(self.DB_PATH)).render_as_string()
        self.DB_PATH.parent.mkdir(parents=True, exist_ok=True)
        self.MEDIA_DIR.mkdir(parents=True, exist_ok=True)


settings = Settings()
