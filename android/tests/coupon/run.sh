#!/bin/bash
# 쿠폰 유효기간 파서(CouponParser) · 저장소(CouponStore) · 1D 바코드(BarcodeDraw) 순수 자바 시험
set -e
cd "$(dirname "$0")/../.."
J=${JAVA_HOME:-$HOME/jdk}
OUT=${TMPDIR:-/tmp}/nv-coupon-jvm; rm -rf $OUT; mkdir -p $OUT
$J/bin/javac -encoding UTF-8 -d $OUT \
  src/kr/newniverse/coupon/CouponParser.java \
  src/kr/newniverse/coupon/CouponStore.java \
  src/kr/newniverse/coupon/BarcodeDraw.java \
  tests/coupon/CouponTest.java
$J/bin/java -cp $OUT kr.newniverse.coupon.CouponTest
