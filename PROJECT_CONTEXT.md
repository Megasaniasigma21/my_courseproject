# Bochkino и Bochflix

Обновлено 6 декабря 2026 года. Корень Android-проекта — `C:\My_corseproject`, исходники сайта — `C:\bochflix-main`.

Приложение обращается к FastAPI напрямую на порту `8000`. Сайт открывается через Nginx на порту `8080` и вызывает тот же FastAPI. Запуск, конфигурация Nginx, переменные окружения и список маршрутов описаны в [ANDROID_BACKEND.md](gemini-project-2/ANDROID_BACKEND.md).

## Код

| Файл или папка | Назначение |
| --- | --- |
| `app/src/main/java/com/example/courseproject/` | Экраны Android, Retrofit, Media3 ExoPlayer и локальные загрузки |
| `UserDatabase.kt`, `SessionCookies.kt` | Вход по логину Bochflix, HttpOnly cookie jar с шифрованием Android Keystore и обновление сессии после `401` |
| `Film.kt`, `CatalogueActivity.kt`, `FilmDetailActivity.kt` | Показ фильмов и сериалов. Сезон и номер эпизода берутся из API, а не из имени файла |
| `OfflineDownloads.kt`, `PlayerActivity.kt` | Скачивание и просмотр из кеша Media3. Запись привязана к серверу, аккаунту и фильму или эпизоду |
| `gemini-project-2/backend/` | FastAPI, каталог сайта, адаптер Android и защищённая раздача видео |
| `gemini-project-2/auth/` | Авторизация сайта на JWT HS256, Argon2id и ротации refresh-токенов |
| `gemini-project-2/user_data/` | История, прогресс, избранное, «Смотреть позже» и ссылки на избранное |
| `gemini-project-2/db/legacy_catalog.py` | Разовый импорт старого каталога в каноническую схему |
| `gemini-project-2/manage_db.py`, `movie_catalog.py` | Наполнение и поиск в общем каталоге |

## Совместимость данных

Каталог SQLite использует `movies`, `categories`, `episodes` и `movies.duration_sec` для расчёта прогресса. В отдельной базе пользователей хранятся аккаунты, сессии и библиотека. Обе базы по умолчанию находятся в `gemini-project-2/data/shared`. Модуль `user_data` читает тот же файл каталога, что и SQLAlchemy.

Из старого каталога перенесены 8 карточек, включая один сериал с 8 эпизодами. Исходная база сохранилась в `gemini-project-2/data/cinema.db`. Старые Android-учётные записи, сессии и владельцы предыдущих загрузок остаются в прежней системе. Папки с медиа и обе базы используются локально. Конфигурация `.env` содержит ключ JWT и исключена из Git.

## Сборка

Android использует Gradle Wrapper 9.6, JDK 25, Android SDK 37 и `minSdk` 24. Адрес backend задаётся свойством `bochkinoApiBaseUrl` в `gradle.properties`. FastAPI поднимается через `gemini-project-2/START_BACKEND.bat` или `python run_server.py` в папке backend.
