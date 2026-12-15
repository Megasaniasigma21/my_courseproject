"""Проверки UT-16–25 и части IT по TEST_PLAN.md на временных SQLite БД."""
import sqlite3

import pytest
from test_user_data import ud_env, _register_login_client
from recommendations.config import RecommendationConfig
from recommendations.pipeline import RankedItem, UserContext, apply_business_rules
from recommendations.strategy import StrategySelector
from recommendations.vectors import SparseVector
from types import SimpleNamespace


@pytest.mark.parametrize("uid,actions,expected", [
    (None, 0, "cold_start"), ("guest", 11, "cold_start"),
    ("alice", 0, "cold_start"), ("alice", 4, "cold_start"),
    ("alice", 5, "hybrid"), ("alice", 9, "hybrid"),
    ("alice", 10, "personal"), ("alice", 11, "personal"),
])
def test_ut20_ut22_strategy_boundaries(uid, actions, expected):
    assert StrategySelector(RecommendationConfig()).select(uid, actions).name == expected


def test_ut23_recommendation_deduplication_and_limit():
    ctx = UserContext("alice", SparseVector(), 0, set(), None, [], {})
    items = [RankedItem(SimpleNamespace(id=i, age_rating=None), 1.0) for i in [1, 1, 2, 3]]
    result = apply_business_rules(items, ctx, 2)
    assert [row.item.id for row in result] == [1, 2]


def test_ut24_empty_catalog():
    from datetime import datetime, timezone
    from recommendations.pipeline import PipelineEnv
    from recommendations.strategy import ColdStartStrategy
    ctx = UserContext(None, SparseVector(), 0, set(), None, [], {})
    env = PipelineEnv(None, None, RecommendationConfig(), datetime.now(timezone.utc))
    assert ColdStartStrategy().build(ctx, env) == []


def test_ut24_new_user_receives_available_catalog_items():
    from datetime import datetime, timezone
    from recommendations.pipeline import PipelineEnv
    from recommendations.snapshot import Item
    from recommendations.strategy import ColdStartStrategy
    now = datetime.now(timezone.utc)
    item = Item(id=17, pnr="TEST17", title="Test film", poster_url=None, mobile_poster=None,
                banner=None, movie_page_url=None, duration=None, quality=None, rating=8.0,
                category_tag="none", genres=(), vec=SparseVector(), added_at=now)
    ctx = UserContext("new-user", SparseVector(), 0, set(), None, [], {17: item})
    env = PipelineEnv(None, None, RecommendationConfig(), now)
    shelves = ColdStartStrategy().build(ctx, env)
    assert [ranked.item.id for shelf in shelves for ranked in shelf.items] == [17]


def test_it01_login_profile_and_invalid_password(ud_env):
    tc = _register_login_client("plan_auth")
    try:
        assert tc.get("/api/mobile/profile").json()["name"] == "plan_auth"
        tc.post("/auth/logout")
        assert tc.post("/auth/login", json={"username": "plan_auth", "password": "wrong-password"}).status_code == 401
        assert tc.get("/api/mobile/profile").status_code == 401
    finally:
        tc.__exit__(None, None, None)


def test_ut16_18_ut25_it06_progress_bounds_and_idempotence(ud_env):
    tc = _register_login_client("plan_progress")
    try:
        def save(movie, position):
            return tc.post("/api/user/progress", json={"movie_id": movie, "position": position})
        below = save(1, 89)
        assert below.status_code == 200 and below.json()["finished"] is False
        at = save(1, 90)
        assert at.status_code == 200 and at.json()["finished"] is True
        assert save(1, 90).json()["updated_at"] == at.json()["updated_at"]
        for bad in (-1, 101):
            assert save(1, bad).status_code == 400
            assert tc.get("/api/user/progress/1").json()["position"] == 90
        limit = save(3, 86400)
        assert limit.status_code == 200 and limit.json()["finished"] is False
        assert save(3, 86401).status_code == 400
        assert tc.get("/api/user/progress/3").json()["position"] == 86400
        assert save(1, 20).json()["finished"] is False
    finally:
        tc.__exit__(None, None, None)


def test_ut19_it07_users_and_episode_positions_are_independent(ud_env):
    with sqlite3.connect(ud_env["movies_db"]) as db:
        db.execute("CREATE TABLE episodes (id INTEGER PRIMARY KEY, movie_id INTEGER, season INTEGER, episode INTEGER, title TEXT, duration TEXT, quality TEXT, video_url TEXT)")
        db.execute("UPDATE movies SET is_series = 1 WHERE id = 4")
        db.executemany("INSERT INTO episodes (movie_id, season, episode, title, duration, quality, video_url) VALUES (4, ?, ?, 'Episode', '10 мин', 'HD', '/movie/video/test.mp4')", [(1, 1), (1, 2), (2, 1)])
    a = _register_login_client("plan_user_a")
    b = _register_login_client("plan_user_b")
    try:
        for tc, season, episode, pos in [(a, 1, 1, 101), (a, 1, 2, 202), (a, 2, 1, 303), (b, 1, 1, 404)]:
            response = tc.post("/api/user/progress", json={"movie_id": 4, "season": season, "episode": episode, "position": pos})
            assert response.status_code == 200, response.text
        for tc, season, episode, pos in [(a, 1, 1, 101), (a, 1, 2, 202), (a, 2, 1, 303), (b, 1, 1, 404)]:
            assert tc.get(f"/api/user/progress/4?season={season}&episode={episode}").json()["position"] == pos
        with sqlite3.connect(ud_env["users_db"]) as db:
            rows = db.execute("SELECT UID, Season, Episode, Time_code FROM Episode_History WHERE movie_id=4").fetchall()
        assert len(rows) == 4 and len({(uid, season, ep) for uid, season, ep, _ in rows}) == 4
    finally:
        a.__exit__(None, None, None)
        b.__exit__(None, None, None)


@pytest.mark.xfail(strict=True, reason="API не принимает версию или время действия клиента для упорядочивания сохранений")
def test_it11_late_stale_progress_should_not_cancel_rewind(ud_env):
    """Имитируем задержку: запись 80 с пришла после более новой перемотки на 20 с.

    API не передаёт порядок действий клиента, поэтому этот тест демонстрирует
    ограничение протокола, а не воспроизводит параллельность самого Android.
    """
    tc = _register_login_client("plan_stale_progress")
    try:
        assert tc.post("/api/user/progress", json={"movie_id": 1, "position": 20}).status_code == 200
        assert tc.post("/api/user/progress", json={"movie_id": 1, "position": 80}).status_code == 200
        assert tc.get("/api/user/progress/1").json()["position"] == 20
    finally:
        tc.__exit__(None, None, None)
