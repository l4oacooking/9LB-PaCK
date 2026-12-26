#!/bin/sh
# Builds the real jar from the last state that works (.check/good), while others are still changing the project. For the finished mod build the project itself.
# usage: sh tools/dev/trial-jar.sh <log>
T=.check/trial-project; rm -rf $T/src; mkdir -p $T/src
for s in main client gametest test; do [ -d src/$s ] && cp -r src/$s $T/src/$s; done
for s in main client gametest; do rm -rf $T/src/$s/java; cp -r .check/good/src/$s/java $T/src/$s/java; done
rm -rf $T/gradle; cp -r gradle $T/gradle; cp build.gradle settings.gradle gradle.properties gradlew gradlew.bat $T/
sh tools/dev/gradle-copy.sh $T .check/trial "$1" remapJar && ls -la .check/trial/build/libs
