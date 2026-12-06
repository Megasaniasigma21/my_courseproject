"""Инициализация общей схемы или разовый перенос каталога Android."""

import argparse
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

from backend.database import init_db
from db.legacy_catalog import import_catalog


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--import-legacy", type=Path, help="Старый файл SQLite, открывается только для чтения")
    args = parser.parse_args()
    if args.import_legacy is None:
        init_db()
    else:
        try:
            movies, episodes = import_catalog(args.import_legacy)
        except (OSError, ValueError) as error:
            parser.exit(1, f"{error}\n")
        print(f"Импортировано карточек: {movies}, эпизодов: {episodes}")
