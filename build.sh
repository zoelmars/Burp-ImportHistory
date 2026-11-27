#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build && mkdir -p build
javac --release 17 -cp libs/montoya-api.jar -d build src/historyimporter/*.java
cp -r resources/. build/
jar --create --file history-importer.jar -C build .
echo "OK -> history-importer.jar"
