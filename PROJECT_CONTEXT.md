# Bochkino · контекст проекта

Состояние рабочей копии на 30 ноября 2026 года. Папка проекта на Windows — `C:\My_corseproject`. В новом чате можно приложить этот файл или попросить открыть `PROJECT_CONTEXT.md` в корне проекта. По таблицам ниже можно найти исходники для конкретной задачи.

## Что это за проект

Bochkino — курсовой Android-кинотеатр. Пользователь регистрируется, входит, выбирает фильмы или сериалы в левом меню, ищет по каталогу, открывает карточку и запускает видео. Android-клиент находится в [`app/`](app/), сервер Bochflix на FastAPI — в [`gemini-project-2/`](gemini-project-2/). Сервер читает каталог и аккаунты из SQLite и отдаёт медиафайлы напрямую. Для обычного локального запуска достаточно FastAPI. Конфигурации Nginx лежат в `nginx/` и `gemini-project-2/deploy/`.

| Слой | Технологии |
| --- | --- |
| Android | Kotlin, Activity и Android Views, AppCompat, DrawerLayout, Retrofit и Gson, OkHttp, Coil, Media3 ExoPlayer |
| Сборка Android | Gradle Wrapper 9.6.0, AGP 9.4.1, JDK 25 для Gradle, `compileSdk` 37, `targetSdk` 35, `minSdk` 24 |
| Backend | Python, FastAPI, Uvicorn, SQLAlchemy, Pydantic Settings, SQLite, PyJWT, cryptography |

## Запуск

**Windows.** Из корня проекта запусти `.\gemini-project-2\START_BACKEND.bat`. Этот скрипт запускает `run_server.py` встроенным Python из `integration-staging/python`. Если используешь отдельное Python-окружение, установи зависимости из `gemini-project-2/requirements.txt` и запусти `run_server.py` из папки backend-проекта.

**Linux.** Выполни эти команды из корня проекта.

```bash
cd gemini-project-2
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r requirements.txt
python run_server.py
```

По умолчанию сервер слушает `0.0.0.0:8000`. С компьютера проверь `http://127.0.0.1:8000/health`. Документация API доступна по `/docs`. Настройки `HOST`, `PORT`, `DEBUG`, `DB_PATH`, `DATABASE_URL`, `MEDIA_DIR` и `AUTH_COOKIE_SECURE` читаются из окружения и файла `gemini-project-2/.env`.

**Android.** В Android Studio открывай корень проекта и запускай конфигурацию `app`. Адрес API задаётся свойством `bochkinoApiBaseUrl` в [`gradle.properties`](gradle.properties) и при сборке попадает в `BuildConfig.BOCHKINO_API_BASE_URL`.

| Устройство | Значение `bochkinoApiBaseUrl` |
| --- | --- |
| Стандартный Android Emulator | `http://10.0.2.2:8000/api/` |
| Физический телефон в той же сети | `http://<IPv4-компьютера-с-backend>:8000/api/` |

После смены адреса пересобери приложение. Локальный HTTP разрешён в `AndroidManifest.xml`. При развёртывании по HTTPS используются защищённые cookie. Если TLS завершается на прокси, можно явно задать `AUTH_COOKIE_SECURE=true`.

## Где искать Android-код

Все перечисленные файлы находятся в [`app/src/main/java/com/example/courseproject/`](app/src/main/java/com/example/courseproject/). Идентификатор приложения — `com.example.courseproject`.

| Файл | За что отвечает |
| --- | --- |
| `MainActivity.kt` | Экран входа, проверка сохранённой сессии при запуске, переход в каталог |
| `RegistrationActivity.kt`, `AccountActivity.kt` | Регистрация, показ профиля и выход из аккаунта |
| `UserDatabase.kt` | Классы `Accounts` и `AccountApi`, общие клиенты Retrofit и OkHttp, обновление JWT при `401` |
| `SessionCookies.kt` | OkHttp `CookieJar`, проверка адреса сервера и срока cookie, шифрование сохранённых cookie через Android Keystore |
| `CatalogueActivity.kt` | Левое меню «Фильмы» / «Сериалы», поиск по загруженному разделу, загрузка и кэш разделов |
| `Film.kt` | `Film`, `FilmDto`, `BochkinoApi`, `FilmRepository`, `Episode`, `Series`, функция `groupSeries()` |
| `FilmDetailActivity.kt` | Карточка фильма или сериала, выбор серии и запуск плеера |
| `PlayerActivity.kt`, `BochkinoUi.kt` | Воспроизведение через Media3 ExoPlayer и общие элементы оформления соответственно |

## Backend, API и каталог

| Файл | За что отвечает |
| --- | --- |
| `gemini-project-2/backend/main.py` | Приложение FastAPI, подключение маршрутов, раздача медиа, запуск миграций при старте |
| `gemini-project-2/backend/config.py` | Настройки сервера и пути к SQLite и медиа |
| `gemini-project-2/backend/database.py`, `models.py` | SQLAlchemy, миграции, таблицы `movies`, `categories`, `users`, `auth_sessions` |
| `gemini-project-2/backend/routes/films.py` | Каталог для Android, фильтрация разделов и абсолютные URL обложек и видео |
| `gemini-project-2/backend/routes/movies.py`, `schemas.py` | Общий API фильмов, категорий и баннеров, схемы запросов и ответов |
| `gemini-project-2/backend/routes/auth.py` | Регистрация, вход, создание и проверка JWT, ротация refresh-токена и отзыв сессий |

Android запрашивает `GET /api/films?section=films` или `GET /api/films?section=series`, а для карточки вызывает `GET /api/films/{id}`. При первом открытии каталога загружаются фильмы. Сериалы подгружаются при выборе раздела, затем результат берётся из кэша экрана. Фильтр backend определяет сериалы по категории со `slug=series`, ID которой берётся из `categories`. В `movies.category_ids` идентификаторы категорий хранятся строкой через запятую.

Каждая серия хранится отдельной строкой в `movies` с уникальным `pnr` из шести символов. Клиент объединяет серии по префиксу файла вида `<код>_s01e01.mp4` или по общему названию в формате `Название — сезон 1, серия 1`. Номера сезона и серии используются для сортировки. Для проверки нового сериала нужны корректная категория, отдельные строки эпизодов и согласованные имена файлов или заголовки.

Обычный каталог берётся с FastAPI. `movies.poster_url` и `movies.movie_page_url` становятся полями `posterUrl` и `videoUrl` в ответе Android API. Coil загружает обложки, ExoPlayer получает прямой URL видео. По умолчанию файлы лежат в `gemini-project-2/media/`, в частности в `banners/`, `posters/` и `video/`. FastAPI раздаёт `/media/...` и `/movie/video/...`. Эти маршруты и общий API из `movies.py` под `/api` и `/api/v1` доступны без JWT. Проверка JWT подключена к каталогу Android и профилю.

**Управление медиатекой.** Из `gemini-project-2` запусти `python movie_catalog.py`. В интерактивном меню можно отдельно указать пути к баннеру, постеру и видео, скопировать файлы в `media` и создать запись в SQLite, либо найти запись по названию, ID или PNR. Опция `--project` задаёт путь к проекту или к `gemini-project-2`. Для дополнительных операций есть `python manage_db.py`, в том числе команды `list`, `show <PNR>` и `init`.

## Авторизация и сессии

| Маршрут | Что происходит |
| --- | --- |
| `POST /api/auth/register` | Создаёт серверный аккаунт. После регистрации пользователь входит отдельно |
| `POST /api/auth/login` | Проверяет пароль, возвращает профиль, устанавливает две cookie |
| `GET /api/auth/me` | Проверяет access JWT и возвращает профиль. Вызывается при восстановлении сессии |
| `POST /api/auth/refresh` | Выпускает оба токена заново в рамках текущей сессии |
| `POST /api/auth/logout` | Отзывает текущую сессию и удаляет обе cookie |

`bochkino_access` — JWT на 1 час с путём `/api`. `bochkino_refresh` — JWT с путём `/api/auth`, срок сессии составляет 14 дней с момента входа. Оба токена передаются в cookie с `HttpOnly` и `SameSite=Strict`. По HTTPS сервер также выставляет `Secure`. Сервер проверяет подпись HS256, назначение, срок и наличие действующей сессии. Android при `401` обновляет токены и один раз повторяет запрос. Обновление заменяет refresh-токен, сохраняя исходную дату окончания сессии. Повторное использование заменённого токена отзывает сессию. Каждый вход создаёт отдельную серверную сессию.

`users` хранит хеш пароля PBKDF2-HMAC-SHA256, зашифрованные Fernet имя и почту, а также HMAC почты для поиска. `auth_sessions` хранит `session_id`, ID пользователя, хеш текущего refresh-токена и время окончания сессии. Ключ Fernet берётся из `PROFILE_ENCRYPTION_KEY` или `gemini-project-2/data/profile.key`. Из него сервер выводит ключ подписи JWT. При переносе существующей SQLite сохрани прежний ключ, чтобы сервер мог расшифровать профили. Переход со старой схемы сессий на JWT требует повторного входа с прежними аккаунтами.

## Что помнить при продолжении

- Последняя проверка JWT дала **24 пройденных теста backend**, включая ротацию, отзыв сессии и миграцию старой схемы. Kotlin-код скомпилировался. Полная сборка APK в среде Codex остановилась на локальном соединении Gradle, поэтому запуск обновлённого приложения на устройстве ещё предстоит подтвердить.
- Тесты находятся в `gemini-project-2/tests/test_backend.py`. Из `gemini-project-2` их запускает `python -m pytest -q tests`. Для тестового прогона или проверки миграций задай отдельную SQLite через `DB_PATH`, поскольку запуск FastAPI вызывает инициализацию базы. Если задан `DATABASE_URL`, он имеет приоритет.
- Рабочая база по умолчанию — `gemini-project-2/data/cinema.db`. При публикации исключай данные пользователей, `profile.key` и медиа. База и часть медиа уже отслеживаются Git, поэтому перед коммитом проверяй список файлов в индексе.
- Сведения о локальных аккаунтах, встроенном каталоге и отдельном `C:\BochkinoVideoServer` в корневом `README.md` относятся к прежней версии. Для связки Android и FastAPI используй [ANDROID_BACKEND.md](gemini-project-2/ANDROID_BACKEND.md) и перечисленные выше исходники.
