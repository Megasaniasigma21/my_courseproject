# Общий backend Bochflix для сайта и Android

Код в `gemini-project-2` основан на сервере из `C:\bochflix-main` с изменениями, описанными в README сайта от 27.11, 02.12 и 05.12.2026. Запускай один экземпляр общего FastAPI на порту `8000`.

| Клиент | Маршрут |
| --- | --- |
| Android | `http://<IPv4-сервера>:8000/api/` в `bochkinoApiBaseUrl`. На эмуляторе используй `10.0.2.2` |
| Сайт | `http://localhost:8080` через Nginx. Запросы к `/api/`, `/auth/` и видео направляются на тот же FastAPI |

## Подключение сайта

1. Укажи `SITE_FRONTEND_DIR=C:/bochflix-main/front-end` в `.env` общего backend, чтобы он мог раздавать изображения и иконки сайта напрямую.
2. Внутри блока `http` конфигурации установленного Nginx подключи `include C:/My_corseproject/gemini-project-2/deploy/nginx.shared.conf;`. Этот блок рассчитан на Windows и уже использует дерево сайта `C:/bochflix-main/front-end`. Если в активной конфигурации уже есть сервер на порту `8080`, замени его блок вместо подключения двух серверов на том же порту.
3. Проверь конфигурацию командой `nginx -t`, затем запусти Nginx или перезагрузи его командой `nginx -s reload`. Открой `http://localhost:8080`.

В существующем развёртывании сайта можно оставить его конфигурацию Nginx с `auth_request` и `mp4`. Направь upstream на общий FastAPI, а все локации с медиаданными — в тот же каталог, который указан в `MEDIA_DIR`. Для этого режима нужны модули Nginx из конфигурации сайта.

## Где хранятся данные

| Настройка | Значение по умолчанию | Содержимое |
| --- | --- | --- |
| `MOVIES_DB_PATH` | `data/shared/cinema.db` | `movies`, `categories`, `episodes`. Идентификаторы фильмов используются и в прогрессе |
| `USERS_DB_PATH` | `data/shared/users.db` | `Users`, `Refresh_Tokens`, `Access_Blacklist`, `User_Session_Version`, история, избранное и список просмотра |
| `MEDIA_DIR` | `media` | Постеры, баннеры, трейлеры и полные видео |

Если сайт уже использует свои SQLite-файлы, задай абсолютные пути в `MOVIES_DB_PATH` и `USERS_DB_PATH`. Для действующих сессий сайта перенеси его `JWT_SECRET_KEY` и настройки cookie через локальный `.env`. Параметр `DB_PATH` принимается как старое имя `MOVIES_DB_PATH`. Все утилиты каталога и модуль пользовательских данных используют эту же выбранную базу.

### Перенос старого каталога Android

В этой рабочей копии каталог уже перенесён в `data/shared/cinema.db`. Импорт в новый пустой каталог можно повторить из папки backend.

```powershell
python migrate_schema.py --import-legacy data/cinema.db
```

Команда открывает источник только для чтения. Фильмы сохраняют ID и PNR, а записи серий с именами вида `<PNR>_s01e01.mp4` группируются в карточку сериала и строки `episodes`. Бывшие Android-аккаунты с email и их сессии остаются в старой базе. Для входа после перехода используется общая учётная запись Bochflix. Старые загрузки привязаны к прежним ID аккаунтов, поэтому в новом профиле доступны загрузки, созданные после перехода.

## Контракты API

| Назначение | Маршруты |
| --- | --- |
| Каталог сайта | `GET /api/v1/movies`, `GET /api/v1/movies/{pnr}`, `GET /api/v1/categories`, `GET /api/v1/banners`. Префикс `/api` тоже поддерживается |
| Каталог Android | `GET /api/films?section=films`, `GET /api/films?section=series`, `GET /api/films/{id}?season=1&episode=2` |
| Общая авторизация | `POST /auth/registration`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `POST /auth/logout-all`, `GET /auth/me` |
| Профиль Android | `GET /api/mobile/profile`. Возвращает логин и стабильный идентификатор владельца локальных загрузок |
| Библиотека и прогресс | `/api/user/*`, публичные ссылки `/api/public/favorites/{token}` |
| Видео | `GET/HEAD /movie/video/{file}`. Требуется access JWT, поддерживается HTTP Range |

Оба клиента отправляют `username` и `password`. Access JWT HS256 живёт 10 минут, непрозрачный refresh-токен — 3 дня по настройкам сайта. Сервер выставляет HttpOnly cookies `access_token` с путём `/` и `refresh_token` с путём `/auth`. Android обновляет access при `401`, принимает ротированную cookie и повторяет запрос один раз. Для локального HTTP оставь `COOKIE_SECURE=false`, а для HTTPS используй `COOKIE_SECURE=true`. При HTTPS сайт и прямое подключение Android должны поддерживать TLS для Secure cookies.

Каталог сайта доступен без входа. Для изменения каталога через HTTP требуется роль `Admin`. Android проверяет сессию для каталога и защищённого потока, фильмы и серии использует из той же SQLite.

```bash
python -m pytest -q tests auth/tests
```
