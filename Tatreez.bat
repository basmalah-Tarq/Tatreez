@echo off
rem Opens the Tatreez window. Builds the program first if needed.
cd /d "%~dp0"
if not exist out\tatreez\App.class call build.bat
set "JBIN="
if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" set "JBIN=C:\Program Files\Android\Android Studio\jbr\bin\"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JBIN=%JAVA_HOME%\bin\"
start "" "%JBIN%javaw" -Xmx1g -cp out tatreez.App %*
