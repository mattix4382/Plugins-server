#!/bin/bash
# uso: ./build.sh <versione>   (servono /tmp/vv/pex = packetevents 2.15.1 scompattato, /tmp/vv/via.jar = ViaVersion 5.13.2)
set -e; cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out/cls sb
javac -nowarn -d sb $(find stubs -name '*.java') 2>&1 | grep -v Picked || true
javac --release 21 -nowarn -cp sb:/tmp/vv/pex:/tmp/vv/via.jar -d out/cls $(find src -name '*.java') 2>&1 | grep -v Picked || true
ls out/cls/it >/dev/null; cp plugin.yml out/cls/
(cd out/cls && jar cf ../../Cuscini-$1.jar .); unzip -l Cuscini-$1.jar | tail -1
