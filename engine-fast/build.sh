#!/bin/bash
# Rebuild the fast-engine classes from the official engine jar.
# usage (from the arena folder): bash fasteng_src/build.sh [engine.jar]
# Writes fasteng/battlecode/world/RobotControllerImpl.class and fasteng/battlecode/common/GameActionException.class.
# arena.py puts fasteng/ ahead of the jar on the classpath; ARENA_STOCK=1 turns that off.
set -e
cd "$(dirname "$0")/.."
JAR=${1:-engine/battlecode25-java-3.1.0.jar}
CP="fasteng_src/lib/asm-9.8.jar:fasteng_src/lib/asm-tree-9.8.jar"
B=$(mktemp -d)
javac -nowarn -cp "$CP:$JAR" -d "$B" fasteng_src/PatchRCI.java fasteng_src/PatchGAE.java
rm -rf fasteng.new && mkdir fasteng.new
java -cp "$B:$CP:$JAR" PatchRCI "$JAR" fasteng.new
java -cp "$B:$CP:$JAR" PatchGAE "$JAR" fasteng.new
rm -rf fasteng && mv fasteng.new fasteng
rm -rf "$B"
find fasteng -name '*.class' -exec md5sum {} \;
