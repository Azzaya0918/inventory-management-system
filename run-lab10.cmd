@echo off
setlocal
cd /d "%~dp0"
if errorlevel 1 exit /b 1
chcp 65001 >nul
if /i "%~1"=="--docker" goto docker
call mvn.cmd -B clean test dependency:copy-dependencies "-DincludeScope=runtime" "-DoutputDirectory=target/lab10-dependency"
if errorlevel 1 (
    echo Build or test failed. The menu was not started.
    exit /b 1
)
java.exe -cp "target/classes;target/lab10-dependency/*" mn.inventory.console.AuthConsole
exit /b %errorlevel%

:docker
docker.exe run --rm -it --mount "type=bind,source=%CD%,target=/source,readonly" --mount "type=bind,source=%CD%\data,target=/app/data" -w /app maven:3.9.9-eclipse-temurin-17 sh -c "cp /source/pom.xml . && cp -R /source/src . && mvn -B -ntp clean test dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target/lab10-dependency && exec java -cp 'target/classes:target/lab10-dependency/*' mn.inventory.console.AuthConsole"
exit /b %errorlevel%
