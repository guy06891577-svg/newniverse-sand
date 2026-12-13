#!/bin/bash
# 갤러리 v2 순수 자바 시험(JVM). 안드로이드 기기 없이 돌아가요.
set -e
cd "$(dirname "$0")/../.."
J=${JAVA_HOME:-$HOME/jdk}
OUT=/tmp/nvgal-jvm; rm -rf $OUT; mkdir -p $OUT
S=src/kr/newniverse/gallery
$J/bin/javac -encoding UTF-8 -d $OUT $S/EditEngine.java $S/DocClassifier.java $S/NoteStore.java tests/jvm/GalleryV2JvmTest.java
$J/bin/java -Djava.awt.headless=true -cp $OUT kr.newniverse.gallery.GalleryV2JvmTest "${1:-/tmp}"
