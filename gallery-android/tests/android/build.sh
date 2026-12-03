#!/bin/bash
# 시험용 APK(서명은 임시 디버그 키 — 릴리스 키 아님): MediaData·MediaServer를 에뮬레이터에서 실제 MediaStore로 시험
set -e; cd "$(dirname "$0")"
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/android-sdk; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
B=/tmp/gallerytest-build; rm -rf $B; mkdir -p $B/classes $B/dex
$BT/aapt2 link -o $B/base.apk -I $JAR --manifest AndroidManifest.xml --min-sdk-version 33 --target-sdk-version 34
javac -Xlint:-deprecation -source 17 -target 17 -encoding UTF-8 -classpath $JAR -d $B/classes TestActivity.java ../../src/kr/newniverse/gallery/MediaData.java ../../src/kr/newniverse/gallery/MediaServer.java
$BT/d8 --release --min-api 33 --lib $JAR --output $B/dex $(find $B/classes -name '*.class')
cp $B/base.apk $B/u.apk; python3 -c "import zipfile;z=zipfile.ZipFile('$B/u.apk','a',zipfile.ZIP_DEFLATED);z.write('$B/dex/classes.dex','classes.dex');z.close()"
$BT/zipalign -f -p 4 $B/u.apk $B/a.apk
[ -f $B/dbg.jks ] || keytool -genkeypair -keystore $B/dbg.jks -storepass android -keypass android -alias t -dname CN=test -keyalg RSA -keysize 2048 -validity 30 >/dev/null 2>&1
$BT/apksigner sign --ks $B/dbg.jks --ks-pass pass:android --out $B/gallerytest.apk $B/a.apk
echo $B/gallerytest.apk
