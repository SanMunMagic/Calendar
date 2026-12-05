#!/usr/bin/env bash
set -euo pipefail
GRADLE_VERSION="9.9.3"
BOOTSTRAP_ROOT="${HOME}/.gradle/vistahive-calendar-poc"
GRADLE_HOME="${BOOTSTRAP_ROOT}/gradle-${GRADLE_VERSION}"
GRADLE_EXE="${GRADLE_HOME}/bin/gradle"

if [[ ! -x "$GRADLE_EXE" ]]; then
  mkdir -p "$BOOTSTRAP_ROOT"
  ZIP_PATH="${BOOTSTRAP_ROOT}/gradle-${GRADLE_VERSION}-bin.zip"
  curl -fL "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o "$ZIP_PATH"
  unzip -oq "$ZIP_PATH" -d "$BOOTSTRAP_ROOT"
  rm -f "$ZIP_PATH"
fi

cd "$(dirname "$0")"
"$GRADLE_EXE" wrapper --gradle-version "$GRADLE_VERSION" --distribution-type bin --no-validate-url
printf '\nDone. Next run: ./gradlew test assembleDebug\n'
