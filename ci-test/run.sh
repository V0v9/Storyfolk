#!/usr/bin/env bash
# Збирає обидва моди разом із тестовим і запускає клієнт у віртуальному дисплеї.
set -euo pipefail
rm -rf build-ci game.log
mkdir -p build-ci/src/main/java build-ci/src/main/resources/META-INF build-ci/run
cp settings.gradle gradle.properties build-ci/
# вікно 1280x720
sed "s/workingDirectory project.file('run')$/&\n            args '--width', '1280', '--height', '720'/" build.gradle > build-ci/build.gradle
for dir in src/main frontline/src/main; do
    cp -r "$dir"/java/. build-ci/src/main/java/
    cp -r "$dir"/resources/. build-ci/src/main/resources/
done
cp -r ci-test/java/. build-ci/src/main/java/
cp ci-test/mods.toml build-ci/src/main/resources/META-INF/mods.toml
cp ci-test/options.txt build-ci/run/
cd build-ci
timeout 900 xvfb-run -a -s "-screen 0 1280x720x24" bash ../gradlew -p . runClient --no-daemon > ../game.log 2>&1 || echo "game exit code $?" >> ../game.log
