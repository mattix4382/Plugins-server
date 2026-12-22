#!/bin/bash
cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out/cls sb
javac -nowarn -d sb $(find stubs papi -name '*.java') 2>&1 | grep -E "error" 
javac --release 21 -nowarn -cp sb -d out/cls $(find src -name '*.java') 2>&1 | grep -E -A3 "error" 
ls out/cls/it/ruoli/RuoliPlugin.class && cp res/*.yml out/cls/ && (cd out/cls && jar cf ../../Ruoli-$1.jar . 2>/dev/null); ls -la Ruoli-$1.jar; unzip -l Ruoli-$1.jar | grep -v META
