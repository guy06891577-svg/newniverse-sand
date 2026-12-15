#!/bin/bash
# QR 내용 나누기(QrParse) 순수 자바 시험: 주소(https/http·줄인 주소·속임)·와이파이·전화·문자·메일·위치·연락처·글자. 런처·갤러리가 같은 QrParse 를 씀.
set -e
cd "$(dirname "$0")/../.."
J=${JAVA_HOME:-$HOME/jdk}
OUT=${TMPDIR:-/tmp}/nv-qr-jvm; rm -rf $OUT; mkdir -p $OUT
cmp -s src/kr/newniverse/qr/QrParse.java ../gallery-android/src/kr/newniverse/qr/QrParse.java || { echo "런처와 갤러리의 QrParse 가 달라요"; exit 1; }
$J/bin/javac -encoding UTF-8 -d $OUT src/kr/newniverse/qr/QrParse.java tests/qr/QrParseTest.java
$J/bin/java -cp $OUT kr.newniverse.qr.QrParseTest
