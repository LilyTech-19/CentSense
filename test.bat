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
    exit /b 1
)

if not exist "out\prod" mkdir "out\prod"
if not exist "out\test" mkdir "out\test"

> "out\prod_sources.txt" (
    for /r "src" %%F in (*.java) do (
        set "SRC_FILE=%%~fF"
        echo "!SRC_FILE:\=/!"
    )
)
"!JAVAC_EXE!" -encoding UTF-8 -Xlint:all -cp "lib\gson.jar" -d "out\prod" @"out\prod_sources.txt"
if errorlevel 1 exit /b 1

> "out\test_sources.txt" (
    for /r "test" %%F in (*.java) do (
        set "TEST_FILE=%%~fF"
        echo "!TEST_FILE:\=/!"
    )
)
"!JAVAC_EXE!" -encoding UTF-8 -Xlint:all -cp "out\prod;lib\gson.jar" -d "out\test" @"out\test_sources.txt"
if errorlevel 1 exit /b 1

"!JAVA_EXE!" -ea -cp "out\prod;out\test;lib\gson.jar" model.CoreModelTest
if errorlevel 1 exit /b 1

"!JAVA_EXE!" -ea -cp "out\prod;out\test;lib\gson.jar" analytics.AnalyticsAndSimulatorTest
if errorlevel 1 exit /b 1

"!JAVA_EXE!" -ea -cp "out\prod;out\test;lib\gson.jar" storage.StorageManagerTest
if errorlevel 1 exit /b 1

echo.
echo All CentSense test suites passed!
exit /b 0
