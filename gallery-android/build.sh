#!/bin/bash
# 뉴니버스 갤러리 APK 빌드 (Gradle 없이 SDK 도구로 직접)  →  build/newniverse-gallery.apk
# 서명: 런처·전화·문자·시계·달력과 같은 고정 릴리스 키 (~/.nv-release/release.jks, 비밀번호는 같은 폴더 storepass 파일). 저장소에 넣지 말 것.
set -e
cd "$(dirname "$0")"
VC=1; VN=1-test
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
SDK=${ANDROID_HOME:-$HOME/android-sdk}; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
KEYDIR=${NV_KEYDIR:-$HOME/.nv-release}
if [ ! -f "$KEYDIR/release.jks" ] || [ ! -f "$KEYDIR/storepass" ]; then
  echo "ERROR: release keystore missing at $KEYDIR (will not create a new one)" >&2
  exit 1
fi
B=build/work
rm -rf $B && mkdir -p $B/gen $B/classes $B/dex
$BT/aapt2 compile --dir res -o $B/res.zip
$BT/aapt2 link -o $B/base.apk -I $JAR --manifest AndroidManifest.xml -A assets --java $B/gen $B/res.zip --auto-add-overlay \
  --min-sdk-version 33 --target-sdk-version 36 --version-code $VC --version-name $VN --replace-version
if ! javac -Xlint:-deprecation -source 17 -target 17 -encoding UTF-8 -classpath $JAR -d $B/classes $(find src -name '*.java') $(find $B/gen -name '*.java') >$B/javac.log 2>&1; then
  cat $B/javac.log; exit 1
fi
grep -v "^Note:" $B/javac.log || true
ls $B/classes/kr/newniverse/gallery/MainActivity.class >/dev/null
$BT/d8 --release --min-api 33 --lib $JAR --output $B/dex $(find $B/classes -name '*.class')
cp $B/base.apk $B/unsigned.apk
python3 -c "import zipfile;z=zipfile.ZipFile('$B/unsigned.apk','a',zipfile.ZIP_DEFLATED);z.write('$B/dex/classes.dex','classes.dex');z.close()"
$BT/zipalign -f -p 4 $B/unsigned.apk $B/aligned.apk
OUT=build/newniverse-gallery.apk
$BT/apksigner sign --ks $KEYDIR/release.jks --ks-key-alias newniverse --ks-pass file:$KEYDIR/storepass --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out $OUT $B/aligned.apk
$BT/apksigner verify $OUT && ls -la $OUT
