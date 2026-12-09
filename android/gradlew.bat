@echo off
setlocal
set "APP_HOME=%~dp0"
if not defined JAVA_HOME (
  java -version >nul 2>nul
  if errorlevel 1 (
    echo Java 17 or newer was not found. Set JAVA_HOME or add Java to PATH.
    exit /b 1
  )
  set "JAVA_CMD=java"
) else (
  set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
)
"%JAVA_CMD%" -classpath "%APP_HOME%gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
endlocal
