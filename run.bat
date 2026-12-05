@echo off
setlocal EnableDelayedExpansion

chcp 65001 >nul
cd /d "%~dp0"

set "JAVAC_EXE="
set "JAVA_EXE="

if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\javac.exe" if exist "%JAVA_HOME%\bin\java.exe" (
        set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"
        set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
    )
)

if not defined JAVAC_EXE (
    for /f "delims=" %%I in ('where javac 2^>nul') do (
        if not defined JAVAC_EXE set "JAVAC_EXE=%%I"
    )
    for /f "delims=" %%I in ('where java 2^>nul') do (
        if not defined JAVA_EXE set "JAVA_EXE=%%I"
    )
)

if not defined JAVAC_EXE (
    for %%R in ("%USERPROFILE%\.jdks" "%ProgramFiles%\Java" "%ProgramFiles%\Eclipse Adoptium" "%ProgramFiles%\Microsoft") do (
        if exist "%%~R" (
            for /d %%D in ("%%~R\*") do (
                if not defined JAVAC_EXE (
                    if exist "%%~D\bin\javac.exe" if exist "%%~D\bin\java.exe" (
                        set "JAVAC_EXE=%%~D\bin\javac.exe"
                        set "JAVA_EXE=%%~D\bin\java.exe"
                    )
                )
            )
        )
    )
)

if not defined JAVAC_EXE (
    echo [ERROR] JDK 17 or newer was not found on this machine.
    echo         Install JDK 17+ or set JAVA_HOME, then re-run run.bat.
    exit /b 1
)

if not exist "out\prod" mkdir "out\prod"

> "out\prod_sources.txt" (
    for /r "src" %%F in (*.java) do (
        set "SRC_FILE=%%~fF"
        echo "!SRC_FILE:\=/!"
    )
)
"!JAVAC_EXE!" -encoding UTF-8 -cp "lib\gson.jar" -d "out\prod" @"out\prod_sources.txt"
if errorlevel 1 (
    echo [ERROR] Compilation failed.
    exit /b 1
)

"!JAVA_EXE!" -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp "out\prod;lib\gson.jar" Main %*
exit /b %errorlevel%
