@echo off
if not exist "bin\com\rag\Main.class" (
    echo [INFO] Binaries not found. Building first...
    call build.bat
    if %ERRORLEVEL% neq 0 exit /b %ERRORLEVEL%
)

echo [INFO] Launching AI Answerer Platform Backend...
java -cp bin com.rag.Main
