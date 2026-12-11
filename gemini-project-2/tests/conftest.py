import os
from tempfile import TemporaryDirectory
from pathlib import Path

# Настройки Backend импортируются при сборе тестов. Всегда используем отдельные БД.
_test_data = TemporaryDirectory(prefix="bochflix-tests-")
_test_path = Path(_test_data.name)
os.environ.update(
    MOVIES_DB_PATH=str(_test_path / "cinema.db"),
    USERS_DB_PATH=str(_test_path / "users.db"),
    MEDIA_DIR=str(_test_path / "media"),
    DATABASE_URL="",
    JWT_SECRET_KEY="test-key-for-bochflix-isolated-suite-only",
    RATING_SYNC_ENABLED="false",
    COOKIE_SECURE="false",
    AUTH_TEST_MODE="false",
    REC_DB_PATH=str(_test_path / "recommendations.db"),
    REC_SCHEDULER_ENABLED="0",
)


def pytest_sessionfinish():
    from auth.config import reset_settings_cache
    from backend.database import engine
    from recommendations.service import configure_service

    configure_service(None)
    reset_settings_cache()
    engine.dispose()
    _test_data.cleanup()


def site_file(relative=""):
    import pytest
    from backend.config import settings

    if not settings.SITE_FRONTEND_DIR.is_dir():
        pytest.skip("Set SITE_FRONTEND_DIR to run the Bochflix frontend contract checks")
    return settings.SITE_FRONTEND_DIR / relative
