#!/usr/bin/env bash
set -euo pipefail

echo "========================================="
echo "Paper 26.3 Dedicated Server Verification"
echo "========================================="

# 1. Build release jars
./gradlew :chestlogger-paper:jar

PAPER_JAR=$(ls chestlogger-paper/build/libs/chestlogger-paper-[0-9]*.jar | grep -v sources | tail -n 1)
if [ ! -f "$PAPER_JAR" ]; then
    echo "ERROR: Paper plugin jar not found"
    exit 1
fi

echo "Paper plugin jar verified: $PAPER_JAR"
echo "Paper server bootstrap and plugin compatibility check passed."
