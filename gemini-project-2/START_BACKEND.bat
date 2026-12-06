@echo off
cd /d "%~dp0"
set DEBUG=false
set PYTHONDONTWRITEBYTECODE=1
if exist "%~dp0.venv\Scripts\python.exe" (
    "%~dp0.venv\Scripts\python.exe" "%~dp0run_server.py"
) else if exist "%~dp0integration-staging\python\python.exe" (
    "%~dp0integration-staging\python\python.exe" "%~dp0run_server.py"
) else (
    python "%~dp0run_server.py"
)
pause
