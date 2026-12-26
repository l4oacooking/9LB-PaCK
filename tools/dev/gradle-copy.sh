#!/bin/sh
# Runs Gradle in a copy, so a game that is open from the project never loses the classes it is using.
# usage: sh gradle-copy.sh <project folder> <copy folder> <log file> <gradle tasks...>
# example: sh gradle-copy.sh . "$SCRATCH/copy" "$SCRATCH/test.log" test compileGametestJava
[ $# -ge 4 ] || { echo 'usage: sh gradle-copy.sh <project> <copy> <log> <tasks...>'; exit 2; }
J=$(node "$(dirname "$0")/jdk.cjs") || exit 2
P=$(cd "$1" && pwd) || exit 2; mkdir -p "$2" "$(dirname "$3")"; C=$(cd "$2" && pwd) || exit 2; L=$(cd "$(dirname "$3")" && pwd)/$(basename "$3"); shift 3
[ -f "$P/build.gradle" ] || { echo "$P is no Gradle project"; exit 2; }
# Only a folder that is empty or that this script made is ever cleared.
[ -f "$C/.gradle-copy" ] || [ -z "$(ls -A "$C")" ] || { echo "$C is not empty and was not made by this script"; exit 2; }
[ "$P" != "$C" ] || { echo 'the copy must be another folder'; exit 2; }
: > "$C/.gradle-copy"
rm -rf "$C/src" "$C/gradle"
cp -r "$P/src" "$C/src" && cp -r "$P/gradle" "$C/gradle" && cp "$P/build.gradle" "$P/settings.gradle" "$P/gradle.properties" "$P/gradlew" "$P/gradlew.bat" "$C/" || exit 2
cd "$C" && sh ./gradlew -Dorg.gradle.java.home="$J" --console=plain "$@" > "$L" 2>&1; E=$?
echo "gradle exit $E"
grep -E "FAILED|BUILD|error:|AssertionFailed" -A3 "$L" | head -40
exit $E
