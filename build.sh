#!/bin/sh
# Сборка через Gradle Wrapper (нужна Java 17 или новее; Gradle скачивается сам).
#   ./build.sh        → traffic-lab.jar со всеми зависимостями (JavaFX для Windows, Linux и macOS)
#   ./build.sh test   → модульные тесты JUnit 5, отчёт build/reports/tests/test/index.html
# В Windows: gradlew.bat fatJar и gradlew.bat test.
set -e
cd "$(dirname "$0")"
if [ "$1" = "test" ]; then
    ./gradlew test
    echo "Отчёт о тестах: build/reports/tests/test/index.html"
else
    ./gradlew fatJar
    cp build/libs/traffic-lab.jar traffic-lab.jar
    echo "Готово: traffic-lab.jar"
fi
