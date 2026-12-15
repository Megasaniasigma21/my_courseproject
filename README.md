# BOCHFLIX

BOCHFLIX — Android-кинотеатр на Kotlin с каталогом фильмов и сериалов. Android и сайт BOCHFLIX используют один процесс FastAPI, общий каталог и общие аккаунты.

## Подключение REST API

Общий backend находится в [`gemini-project-2`](gemini-project-2/). Android обращается напрямую к порту `8000`. Браузер открывает сайт через Nginx на порту `8080`, а Nginx пересылает запросы тому же FastAPI. Настройки сайта и перенос базы описаны в [ANDROID_BACKEND.md](gemini-project-2/ANDROID_BACKEND.md).

### Через `run_server.py`

Установи Python 3.13. Создай `gemini-project-2/.env` по `.env.example` и заполни `JWT_SECRET_KEY`. Локальный ключ можно сгенерировать командой `python -c "import secrets; print(secrets.token_urlsafe(48))"`. Для переноса существующих сессий сайта используй его текущий ключ.

В PowerShell на Windows выполни команды из корня проекта.

```powershell
cd gemini-project-2
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe run_server.py
```

На Linux или macOS выполни команды в терминале:

```bash
cd gemini-project-2
python3 -m venv .venv
./.venv/bin/python -m pip install -r requirements.txt
./.venv/bin/python run_server.py
```

### Через `START_BACKEND.bat` на Windows

Скрипт выбирает `.venv`, встроенный Python или системный `python`. Запусти BAT двойным щелчком или из корня проекта в PowerShell.

```powershell
.\gemini-project-2\START_BACKEND.bat
```

### Проверка сервера

Оставь сервер запущенным. По умолчанию он слушает порт `8000`. Открой [адрес проверки](http://127.0.0.1:8000/health) на компьютере с сервером. В ответ должно прийти `{"status":"ok"}`. Список маршрутов доступен в [Swagger UI](http://127.0.0.1:8000/docs).

## Запуск Android-приложения

1. Открой корень проекта в Android Studio. Для сборки понадобятся Android SDK 37 и JDK 25 для Gradle.
2. В [`gradle.properties`](gradle.properties) укажи адрес FastAPI для своего устройства.

   | Устройство | Строка в `gradle.properties` |
   | --- | --- |
   | Android Emulator на компьютере с сервером | `bochkinoApiBaseUrl=http://10.0.2.2:8000/api/` |
   | Телефон в одной локальной сети с сервером | `bochkinoApiBaseUrl=http://<IPv4-компьютера>:8000/api/` |

   Для телефона подставь IPv4 компьютера с сервером. В Windows его можно посмотреть командой `ipconfig`. Если адрес меняется, обнови свойство и пересобери приложение.
3. Выполни Gradle Sync, выбери устройство и запусти конфигурацию `app`. Введи логин и пароль от BOCHFLIX. Зарегистрировать общий аккаунт можно и на сайте, и в приложении.

Если телефон не подключается, открой в его браузере `http://<IPv4-компьютера>:8000/health`. Проверь адрес, общую сеть и доступ к порту `8000` в брандмауэре компьютера.

## Каталог и медиафайлы

По умолчанию FastAPI хранит каталог и аккаунты в `gemini-project-2/data/shared/`, а постеры и видео берёт из `gemini-project-2/media/`. Чтобы добавить фильм в общий каталог, запусти [`movie_catalog.py`](gemini-project-2/movie_catalog.py) из папки `gemini-project-2` тем же Python и укажи пути к баннеру, постеру и видео.

Сведения об авторах и лицензиях демоматериалов указаны в [`ATTRIBUTION.txt`](app/src/main/assets/ATTRIBUTION.txt).

## История изменений

| Дата | Коммит | Изменения |
| --- | --- | --- |
| 15.12.2026 | Тестирование | Добавлена папка с тестами и их результатами (`TEST_RESULTS.md`) |
| 11.12.2026 | Рекомендации и прогресс просмотра | Подключены рекомендации в тестовом backend и приложении, сохранение и восстановление позиции онлайн-просмотра; результаты проверок описаны в `TESTS.md`. |
| 06.12.2026 | Общий backend BOCHFLIX | Сайт и Android используют один FastAPI, общие базы каталога и аккаунтов и авторизацию BOCHFLIX. Добавлены миграция эпизодов, защищённая загрузка для офлайн-просмотра, тесты совместимости и конфигурация Nginx для сайта. |
| 30.11.2026 | [`1d4b9ac`](https://github.com/Megasaniasigma21/my_courseproject/commit/1d4b9ac886960fd13ff70c746bcae57fc4302c2d) | Описан локальный запуск FastAPI через `run_server.py` и `START_BACKEND.bat`, проверка сервера и настройка Android. Из корня репозитория убрана папка Nginx за ненадобностью. |
| 30.11.2026 | [`dc16f9d`](https://github.com/Megasaniasigma21/my_courseproject/commit/dc16f9dff5612218f3b74fcce7b9b6c69f709086) | Уточнена инструкция по настройке адреса FastAPI для Android в локальной сети. |
| 30.11.2026 | [`568f65b`](https://github.com/Megasaniasigma21/my_courseproject/commit/568f65be9b001bb58301bd7acbd3745f51654cc4) | В README описаны Android-приложение, запуск, подключение REST API и материалы демонстрационного каталога. |
| 30.11.2026 | [`ce691c6`](https://github.com/Megasaniasigma21/my_courseproject/commit/ce691c6fd9ae376d085e65c5f319cb3244331b3d) | Добавлены JWT-авторизация, ротация refresh-токена, шифрование cookie на Android, тесты и `PROJECT_CONTEXT.md`. |
| 27.11.2026 | [`46187e0`](https://github.com/Megasaniasigma21/my_courseproject/commit/46187e05caca94407b8e6dee7c0fb39dbfb94dcc) | Обновлены Android-каталог и API, добавлены выбор фильмов и сериалов, постеры и утилита ведения каталога. |
| 22.11.2026 | [`69d80d3`](https://github.com/Megasaniasigma21/my_courseproject/commit/69d80d3873bc8a91fbe078158bfcf5269c4e9e7e) | В репозиторий импортированы Android-клиент, FastAPI, конфигурация Nginx и карта проекта. |
| 22.11.2026 | [`6793274`](https://github.com/Megasaniasigma21/my_courseproject/commit/67932749d39081cdf6f2f9d9354d3390b5a889d7) | Создана исходная документация проекта на GitHub. |

В отдельной локальной истории от 07.11.2026 коммит `c3d1cef` сохранил тестовую версию проекта, а `d757f69` дополнил `.gitignore`.
