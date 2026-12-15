"""Изолированное окружение для тестов из папки проекта tests."""
import os
import sys
from pathlib import Path
from tempfile import TemporaryDirectory

BACKEND = Path(__file__).resolve().parents[1] / "gemini-project-2"
sys.path.insert(0, str(BACKEND))
sys.path.insert(0, str(BACKEND / "tests"))
_temporary = TemporaryDirectory(prefix="bochflix-plan-")
_root = Path(_temporary.name)
os.environ.update(
    MOVIES_DB_PATH=str(_root / "cinema.db"), USERS_DB_PATH=str(_root / "users.db"),
    MEDIA_DIR=str(_root / "media"), REC_DB_PATH=str(_root / "recommendations.db"),
    DATABASE_URL="", JWT_SECRET_KEY="isolated-tests-only-secret-key-1234567890",
    RATING_SYNC_ENABLED="false", REC_SCHEDULER_ENABLED="0", COOKIE_SECURE="false",
    AUTH_TEST_MODE="false",
)


def site_file(relative=""):
    import pytest
    from backend.config import settings
    if not settings.SITE_FRONTEND_DIR.is_dir():
        pytest.skip("SITE_FRONTEND_DIR is not configured")
    return settings.SITE_FRONTEND_DIR / relative


def pytest_sessionfinish():
    from auth.config import reset_settings_cache
    from backend.database import engine
    from recommendations.service import configure_service
    configure_service(None)
    reset_settings_cache()
    engine.dispose()
    _temporary.cleanup()
