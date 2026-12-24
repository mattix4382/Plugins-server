#!/bin/bash
# uso: ./build.sh <versione>   (serve /home/claude/adv5cls (5.2.0, quella del server) = Adventure compilato)
cd "$(dirname "$0")"; rm -rf out sb; mkdir -p out sb
javac -nowarn -proc:none -cp ../adv5cls -d sb $(find stubs -name '*.java') 2>&1 | grep -v Picked | grep -v "^Note"
javac --release 21 -nowarn -proc:none -Xmaxerrs 100 -cp ../adv5cls:sb -d out $(find src -name '*.java') 2>&1 | grep -v Picked | grep -v "^Note"
cp plugin.yml res/dizionario.txt out/; printf 'paperweight-mappings-namespace: mojang\n' > /tmp/mf
jar cfm Lingua-$1.jar /tmp/mf -C out . 2>/dev/null; ls -la Lingua-$1.jar
