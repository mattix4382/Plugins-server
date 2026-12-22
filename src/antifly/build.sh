#!/bin/bash
cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out/cls sb
javac -nowarn -d sb $(find stubs -name '*.java') 2>&1 | grep -A2 error
javac --release 21 -nowarn -cp sb -d out/cls $(find src -name '*.java') 2>&1 | grep -A3 error
[ -f out/cls/it/antifly/AntiFlyPlugin.class ] || exit 1
cp res/*.yml out/cls/; (cd out/cls && jar cf ../../AntiFly-$1.jar . 2>/dev/null); ls -la AntiFly-$1.jar
