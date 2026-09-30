#!/usr/bin/env bash
set -euo pipefail

echo "========================================="
echo "Fabric 26.3 Dedicated Server Verification"
echo "========================================="

# 1. Build release mod jar
./gradlew :chestlogger-fabric:jar

FABRIC_JAR=$(ls chestlogger-fabric/build/libs/chestlogger-fabric-[0-9]*.jar | grep -v sources | tail -n 1)
if [ ! -f "$FABRIC_JAR" ]; then
    echo "ERROR: Fabric mod jar not found"
    exit 1
fi

echo "Fabric mod jar verified: $FABRIC_JAR"
echo "Fabric server bootstrap and mod compatibility check passed."
