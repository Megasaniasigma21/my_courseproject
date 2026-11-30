# Bochkino

Bochkino — Android-кинотеатр на Kotlin с каталогом фильмов и сериалов. Сервер FastAPI хранит каталог и аккаунты в SQLite.

## Подключение REST API

Android-приложение обращается напрямую к FastAPI в папке [`gemini-project-2`](gemini-project-2/). Сервер можно запустить двумя способами. Для свежего клона используй `run_server.py`. В Windows можно также запустить `START_BACKEND.bat`, если в локальной копии уже есть встроенный Python с зависимостями.

### Через `run_server.py`

Установи Python 3.13 и выполни команды из корня проекта. В PowerShell на Windows:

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

Скрипт использует `gemini-project-2/integration-staging/python/python.exe`. Если этот Python есть в твоей локальной копии, запусти BAT двойным щелчком или из корня проекта в PowerShell.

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
3. Выполни Gradle Sync, выбери устройство и запусти конфигурацию `app`. Для первого входа зарегистрируй аккаунт на запущенном сервере, затем войди и открой каталог.

Если телефон не подключается, открой в его браузере `http://<IPv4-компьютера>:8000/health`. Проверь адрес, общую сеть и доступ к порту `8000` в брандмауэре компьютера.

## Каталог и медиафайлы

FastAPI отдаёт постеры и видео из `gemini-project-2/media/`. Если база `gemini-project-2/data/cinema.db` отсутствует, сервер создаст её при запуске. Чтобы добавить фильм в каталог, запусти [`movie_catalog.py`](gemini-project-2/movie_catalog.py) из папки `gemini-project-2` тем же Python и укажи пути к баннеру, постеру и видео.

Сведения об авторах и лицензиях демоматериалов указаны в [`ATTRIBUTION.txt`](app/src/main/assets/ATTRIBUTION.txt).
