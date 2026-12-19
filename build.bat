@echo off
rem Compiles Tatreez into the "out" folder. Needs a JDK 17 or newer.
cd /d "%~dp0"
call :findjava
if exist out rmdir /s /q out
dir /s /b src\*.java > sources.txt
"%JBIN%javac" -encoding UTF-8 -d out @sources.txt
del sources.txt
if errorlevel 1 (echo Build failed. & pause & exit /b 1)
echo Build finished.
exit /b 0

:findjava
set "JBIN="
if exist "C:\Program Files\Android\Android Studio\jbr\bin\javac.exe" set "JBIN=C:\Program Files\Android\Android Studio\jbr\bin\"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JBIN=%JAVA_HOME%\bin\"
exit /b 0
