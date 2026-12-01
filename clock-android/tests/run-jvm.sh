#!/bin/bash
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
OUT=tests/out
rm -rf "$OUT" && mkdir -p "$OUT"
javac -encoding UTF-8 -source 17 -target 17 -d "$OUT"   src/kr/newniverse/clock/Holidays.java   src/kr/newniverse/clock/AlarmItem.java   src/kr/newniverse/clock/AlarmSchedule.java   tests/AlarmScheduleTest.java
java -cp "$OUT" kr.newniverse.clock.AlarmScheduleTest assets/holidays.json
