#!/bin/bash
set -e
cd "$(dirname "$0")"
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}
export PATH=$JAVA_HOME/bin:$PATH
OUT=/tmp/nv-sched-test
rm -rf "$OUT" && mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" ../../src/kr/newniverse/sched/SchedParser.java ../../src/kr/newniverse/sched/SchedUrlFetch.java SchedTest.java
java -cp "$OUT" SchedTest
