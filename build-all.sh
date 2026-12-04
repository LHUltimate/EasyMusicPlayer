#!/usr/bin/env bash
set -u
cd /c/Users/LHUlt/Downloads/template-mod-template-26.3
cp gradle.properties /tmp/gp.backup
mkdir -p dist
rm -f dist/*.jar

one() {
  MC=$1; API=$2; PACK=$3
  sed -i "s/^minecraft_version=.*/minecraft_version=${MC}/; s/^fabric_api_version=.*/fabric_api_version=${API}/" gradle.properties
  ./gradlew build --no-configuration-cache --rerun-tasks --console=plain -Pcompat="$PACK" -PmcRange="~${MC}" > "/tmp/b-$MC.log" 2>&1
  ST=$?
  if [ "$ST" -ne 0 ]; then
    echo "FAIL $MC"
    grep -A5 "error:" "/tmp/b-$MC.log" | head -30
  else
    JAR="build/libs/EasyMusicPlayer-v1.0.0-mc${MC}.jar"
    cp "$JAR" dist/
    RANGE=$(unzip -p "$JAR" fabric.mod.json | tr ',' '\n' | grep -o '"minecraft":"[^"]*"')
    echo "ok $MC  $RANGE"
  fi
  cp /tmp/gp.backup gradle.properties
}

one 26.3 "0.168.0+26.3" gui
one 26.2 "0.161.0+26.2" gui
one 26.1.2 "0.155.3+26.1.2" mc261
one 26.1.1 "0.145.4+26.1.1" mc261
one 26.1 "0.145.1+26.1" mc261

echo "== dist =="
ls dist
echo "== restored =="
grep -E "minecraft_version|fabric_api" gradle.properties
