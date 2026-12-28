#!/usr/bin/env bash
# Build against user-provided, locally authorized Minecraft/Fabric jars.
set -euo pipefail
cd "$(dirname "$0")"
: "${MC_JAR:?Set MC_JAR to Minecraft Java 26.3 client or mapped server jar}"
: "${FABRIC_API_JAR:?Set FABRIC_API_JAR to Fabric API for 26.3}"
: "${FABRIC_LOADER_JAR:?Set FABRIC_LOADER_JAR to compatible Fabric loader jar}"
: "${MC_LIB_DIR:?Set MC_LIB_DIR to Minecraft libraries directory}"
JAVA_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}java"; JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"; JAR="${JAVA_HOME:+$JAVA_HOME/bin/}jar"
mkdir -p build
stage="$(mktemp -d build/.native-XXXXXXXX)"
trap 'rm -rf -- "$stage"' EXIT
mkdir -p "$stage"/{classes,deps,test}
python3 - "$FABRIC_API_JAR" "$stage/deps" <<'PY'
import sys,zipfile
from pathlib import Path
with zipfile.ZipFile(sys.argv[1]) as z:
 for name in z.namelist():
  if name.startswith('META-INF/jars/') and name.endswith('.jar'):(Path(sys.argv[2])/Path(name).name).write_bytes(z.read(name))
PY
cp="$MC_JAR:$FABRIC_API_JAR:$FABRIC_LOADER_JAR:$(find "$MC_LIB_DIR" "$stage/deps" -type f -name '*.jar' -printf '%p:' | sed 's/:$//')"
mapfile -d '' sources < <(find src/main/java -name '*.java' -print0)
mapfile -d '' tests < <(find src/test/java -name '*.java' -print0)
"$JAVAC" --release 25 -proc:none -cp "$cp" -d "$stage/classes" "${sources[@]}"
cp -r src/main/resources/. "$stage/classes/"
cp LICENSE "$stage/classes/"
"$JAVAC" --release 25 -cp "$stage/classes" -d "$stage/test" "${tests[@]}"
"$JAVA_BIN" -cp "$stage/classes:$stage/test" io.github.xingwangzhe.nativeparkour.CoursePlanTest
"$JAVA_BIN" -cp "$stage/classes:$stage/test" io.github.xingwangzhe.nativeparkour.SpatialCoursePlanTest
"$JAR" --create --date=2000-01-01T00:00:00Z --file "$stage/mod.jar" -C "$stage/classes" .
version="$(python3 -c 'import json; print(json.load(open("src/main/resources/fabric.mod.json"))["version"])')"
mv "$stage/mod.jar" "build/nativeparkour-$version.jar"
