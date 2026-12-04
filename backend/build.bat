@echo off
setlocal enabledelayedexpansion

echo [INFO] Compiling AI Answerer Platform (Java 21)...
if not exist "bin" mkdir "bin"

set "JAVA_FILES="
for /r "src" %%f in (*.java) do (
    set "JAVA_FILES=!JAVA_FILES! "%%f""
)

javac -encoding UTF-8 -d bin %JAVA_FILES%
if %ERRORLEVEL% equ 0 (
    echo [SUCCESS] Backend compiled successfully into bin/
) else (
    echo [ERROR] Compilation failed.
    exit /b %ERRORLEVEL%
)
