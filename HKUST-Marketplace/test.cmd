@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "C:\Program Files\Java\latest\jdk-21\bin\javac.exe" set "JAVA_HOME=C:\Program Files\Java\latest\jdk-21"
if not defined JAVA_HOME for /d %%D in ("%USERPROFILE%\.jdks\jdk-21*") do if not defined JAVA_HOME set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME (
  echo JAVA_HOME is not set. Install JDK 21 and set JAVA_HOME before running tests.
  pause
  exit /b 1
)
call mvnw.cmd clean verify "-Dmarketplace.uiTest=true"
if errorlevel 1 pause
