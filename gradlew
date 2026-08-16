#!/bin/sh
# Minimal gradlew shim.
#
# The full gradle-wrapper.jar can't be authored in this proot env, so CI
# bootstraps it via `gradle wrapper`, which regenerates THIS file into the real
# wrapper. Until then, this shim:
#   1. Uses the bootstrapped wrapper if the jar exists.
#   2. Else delegates to a system `gradle`.
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

# If a real wrapper jar was generated, run the standard wrapper mechanism.
if [ -f "$SCRIPT_DIR/gradle/wrapper/gradle-wrapper.jar" ]; then
  if command -v java >/dev/null 2>&1; then
    exec java -classpath "$SCRIPT_DIR/gradle/wrapper/gradle-wrapper.jar" \
      org.gradle.wrapper.GradleWrapperMain "$@"
  fi
fi

# Fall back to a system-installed gradle.
if command -v gradle >/dev/null 2>&1; then
  exec gradle "$@"
fi

echo "error: no gradle wrapper jar and no system gradle. Run CI (which bootstraps the wrapper) or install Gradle 8.13 locally." >&2
exit 1
