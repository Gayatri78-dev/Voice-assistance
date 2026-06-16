@echo off
setlocal
echo ============================================
echo   Gemma 3 1B - One Time Local Setup
echo ============================================
echo.

set "OLLAMA_EXE="
where ollama >nul 2>nul
IF %ERRORLEVEL% EQU 0 set "OLLAMA_EXE=ollama"
IF NOT DEFINED OLLAMA_EXE IF EXIST "%LOCALAPPDATA%\Programs\Ollama\ollama.exe" set "OLLAMA_EXE=%LOCALAPPDATA%\Programs\Ollama\ollama.exe"

IF NOT DEFINED OLLAMA_EXE (
    echo [1] Ollama is not installed. Downloading the official installer...
    powershell -NoProfile -ExecutionPolicy Bypass -Command "irm https://ollama.com/install.ps1 | iex"
    IF %ERRORLEVEL% NEQ 0 (
        echo.
        echo [ERROR] Ollama installation failed.
        echo Install it manually from https://ollama.com/download/windows
        pause
        exit /b 1
    )
)

IF NOT DEFINED OLLAMA_EXE IF EXIST "%LOCALAPPDATA%\Programs\Ollama\ollama.exe" set "OLLAMA_EXE=%LOCALAPPDATA%\Programs\Ollama\ollama.exe"
IF NOT DEFINED OLLAMA_EXE (
    echo.
    echo [INFO] Ollama was installed. Close this window and run setup_gemma.bat again.
    pause
    exit /b 0
)

echo [1] Ollama is available.
echo [2] Downloading Gemma 3 1B model...
"%OLLAMA_EXE%" pull gemma3:1b
IF %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Model download failed. Check your internet connection and try again.
    pause
    exit /b 1
)

echo.
echo [OK] Gemma 3 1B is ready.
echo Start the app with run.bat and press F7 after typing a sentence.
pause
