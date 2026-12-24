#!/bin/bash
# uso: ./build.sh <versione>   (serve /home/claude/advcls = Adventure compilato)
cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out sb
javac -nowarn -proc:none -cp ../advcls -d sb $(find stubs -name '*.java') 2>&1 | grep -v Picked | grep -v "^Note"
javac --release 21 -nowarn -proc:none -Xmaxerrs 100 -cp ../advcls:sb -d out $(find src -name '*.java') 2>&1 | grep -v Picked | grep -v "^Note"
cp plugin.yml res/dizionario.txt out/; printf 'paperweight-mappings-namespace: mojang\n' > /tmp/mf
jar cfm Lingua-$1.jar /tmp/mf -C out . 2>/dev/null; ls -la Lingua-$1.jar
