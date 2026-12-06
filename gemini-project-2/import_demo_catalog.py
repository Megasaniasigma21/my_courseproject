"""Импорт демонстрационных роликов в общий каталог с исходными PNR."""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from sqlalchemy import select

from backend.database import SessionLocal, init_db
from backend.models import Movie


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, nargs="?", default=Path(r"C:\BochkinoVideoServer\catalog.json"))
    demos = json.loads(parser.parse_args().source.read_text(encoding="utf-8"))
    init_db()
    with SessionLocal.begin() as db:
        for demo, pnr in zip(demos, ("RVR001", "RVR002")):
            if db.scalar(select(Movie.id).where(Movie.pnr == pnr)) is not None:
                continue
            poster = f"/media/posters/{demo['posterUrl']}.jpg"
            db.add(Movie(
                pnr=pnr, title=demo["title"], description=demo["description"], duration=demo["duration"],
                quality="SD", poster_url=poster, banner="", mobile_poster=poster, year=demo["year"],
                rating=demo["rating"], movie_page_url=f"/movie/video/{demo['videoUrl']}.webm",
            ))
