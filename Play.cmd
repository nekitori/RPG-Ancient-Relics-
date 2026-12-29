@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if exist ".tools\jdk-21\bin\javac.exe" set "JAVA_HOME=%CD%\.tools\jdk-21"
call gradlew.bat runClient
if errorlevel 1 (
    echo Launch failed. Check the first error above and START-HERE.html.
    pause
    exit /b 1
)
