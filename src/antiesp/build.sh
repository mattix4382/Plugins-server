#!/bin/bash
# uso: ./build.sh <versione> <packetevents-spigot.jar>
set -e; cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out/cls sb
find stubs -name '*.java' > /tmp/st.txt; javac -nowarn -cp "$2" -d sb @/tmp/st.txt 2>&1 | grep -v Picked || true
javac --release 21 -nowarn -Xmaxerrs 200 -cp "$2:sb" -d out/cls $(find src -name '*.java') 2>&1 | grep -v Picked || true
ls out/cls/it >/dev/null; cp plugin.yml out/cls/; N=$(grep '^name:' plugin.yml | awk '{print $2}')
(cd out/cls && jar cf ../../$N-$1.jar .); ls -la $N-$1.jar; unzip -l $N-$1.jar | tail -1
