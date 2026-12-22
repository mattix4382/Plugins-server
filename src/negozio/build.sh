#!/bin/bash
set -e; cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out/cls sb
find stubs -name '*.java' > /tmp/stn.txt; javac -nowarn -d sb @/tmp/stn.txt 2>&1 | grep -v "Picked\|JAVA_TOOL\|_JAVA" || true
javac --release 21 -nowarn -cp sb -d out/cls $(find src -name '*.java') 2>&1 | grep -v "Picked\|JAVA_TOOL\|_JAVA" | grep -E "error|symbol|location" | head -60 || true
ls out/cls/it/negozio/NegozioPlugin.class >/dev/null 2>&1 || exit 1
cp res/*.yml out/cls/; (cd out/cls && jar cf ../../Negozio-$1.jar .); ls -la Negozio-$1.jar
