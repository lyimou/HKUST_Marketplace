@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "C:\Program Files\Java\latest\jdk-21\bin\javac.exe" set "JAVA_HOME=C:\Program Files\Java\latest\jdk-21"
call mvnw.cmd javafx:run
if errorlevel 1 pause
