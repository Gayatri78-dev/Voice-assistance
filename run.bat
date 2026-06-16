@echo off
echo ============================================
echo   Typing Assistant - Launcher
echo ============================================
echo.
echo [1] Compiling...
javac -encoding UTF-8 TypingTutor.java SmartSuggestionEngine.java WeakWordManager.java DatabaseManager.java
IF %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Compilation failed! Please check TypingTutor.java
    pause
    exit /b 1
)
echo [OK] Compilation successful!
echo.
echo [2] Starting Application...
java TypingTutor
pause
