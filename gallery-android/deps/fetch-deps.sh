#!/bin/bash
# QR 읽기(ML Kit 바코드, 기기 안 번들 모델 17.3.0) 부품 내려받기 → ~/.nv-deps/mlkit-barcode/*.aar|*.jar
# 버전은 mlkit-barcode-pom.xml 에 고정. appcompat·fragment 는 안 씀.
set -e
cd "$(dirname "$0")"
OUT=${NV_QR_DEPS:-$HOME/.nv-deps/mlkit-barcode}; mkdir -p "$OUT"
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}
MVN=${MVN:-$HOME/tools/apache-maven-3.9.9/bin/mvn}
"$MVN" -q -f mlkit-barcode-pom.xml dependency:copy-dependencies -DoutputDirectory="$OUT" -DexcludeTransitive=false
ls "$OUT"
