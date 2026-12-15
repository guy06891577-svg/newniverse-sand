#!/bin/bash
# 뉴니버스 갤러리 APK 빌드 (Gradle 없이 SDK 도구로 직접)  →  build/newniverse-gallery.apk
# 서명: 런처·전화·문자·시계·달력과 같은 고정 릴리스 키 (~/.nv-release/release.jks, 비밀번호는 같은 폴더 storepass 파일). 저장소에 넣지 말 것.
set -e
cd "$(dirname "$0")"
VC=3; VN=3-test
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
SDK=${ANDROID_HOME:-$HOME/android-sdk}; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
KEYDIR=${NV_KEYDIR:-$HOME/.nv-release}
if [ ! -f "$KEYDIR/release.jks" ] || [ ! -f "$KEYDIR/storepass" ]; then
  echo "ERROR: release keystore missing at $KEYDIR (will not create a new one)" >&2
  exit 1
fi
B=build/work
rm -rf $B && mkdir -p $B/gen $B/classes $B/dex
# v3: QR 읽기용 ML Kit 바코드(기기 안 번들 모델) 부품. deps/fetch-deps.sh 로 ~/.nv-deps/mlkit-barcode 에 미리 받아 둠
#     NV_ABIS: 넣을 CPU 종류 (기본 arm64-v8a armeabi-v7a = 실제 폰. 에뮬레이터 시험은 x86_64 추가)
DEPS=${NV_QR_DEPS:-$HOME/.nv-deps/mlkit-barcode}
ABIS=${NV_ABIS:-"arm64-v8a armeabi-v7a"}
ls $DEPS/barcode-scanning-17.3.0.aar >/dev/null 2>&1 || { echo "ML Kit 바코드 부품 없음: deps/fetch-deps.sh 먼저"; exit 1; }
mkdir -p $B/aar $B/libres
LIBJARS=""; PKGS=""; LIBRES=""; ASSETS="-A assets"
for f in $DEPS/*.aar; do
  n=$(basename $f .aar); dd=$B/aar/$n; mkdir -p $dd; (cd $dd && unzip -oq $f)
  [ -f $dd/classes.jar ] && LIBJARS="$LIBJARS:$dd/classes.jar"
  [ -d $dd/libs ] && for jj in $dd/libs/*.jar; do LIBJARS="$LIBJARS:$jj"; done
  p=$(python3 -c "import re;print(re.search(r'package=\"([^\"]+)\"',open('$dd/AndroidManifest.xml').read()).group(1))")
  if [ -d $dd/res ] && [ -n "$(ls -A $dd/res)" ]; then $BT/aapt2 compile --dir $dd/res -o $B/libres/$n.zip; LIBRES="$LIBRES $B/libres/$n.zip"; PKGS="$PKGS:$p"; fi
  [ -d $dd/assets ] && ASSETS="$ASSETS -A $dd/assets"
done
for f in $DEPS/*.jar; do LIBJARS="$LIBJARS:$f"; done
LIBJARS=${LIBJARS#:}; PKGS=${PKGS#:}
# 리소스 컴파일/링크 (모델 파일은 압축하지 않음)
$BT/aapt2 compile --dir res -o $B/res.zip
$BT/aapt2 link -o $B/base.apk -I $JAR --manifest AndroidManifest.xml $ASSETS --java $B/gen $LIBRES $B/res.zip --auto-add-overlay --extra-packages "$PKGS" \
  --no-compress-regex "(\.tflite|\.binarypb|\.bincfg|\.fb|\.pb|_model)$" \
  --min-sdk-version 33 --target-sdk-version 36 --version-code $VC --version-name $VN --replace-version
if ! javac -Xlint:-deprecation -source 17 -target 17 -encoding UTF-8 -classpath $JAR:$LIBJARS -d $B/classes $(find src -name '*.java') $(find $B/gen -name '*.java') >$B/javac.log 2>&1; then
  cat $B/javac.log; exit 1
fi
grep -v "^Note:" $B/javac.log || true
ls $B/classes/kr/newniverse/gallery/MainActivity.class >/dev/null
$BT/d8 --release --min-api 33 --lib $JAR --output $B/dex $(find $B/classes -name '*.class') ${LIBJARS//:/ } 2>&1 | grep -v "^Warning" || true
ls $B/dex/classes.dex >/dev/null
cp $B/base.apk $B/unsigned.apk
python3 - "$B" "$ABIS" <<'PY2'
import zipfile,os,sys,glob
B,abis=sys.argv[1],sys.argv[2].split()
z=zipfile.ZipFile(B+'/unsigned.apk','a',zipfile.ZIP_DEFLATED)
for f in sorted(os.listdir(B+'/dex')):
  if f.endswith('.dex'): z.write(B+'/dex/'+f,f)
for so in glob.glob(B+'/aar/*/jni/*/*.so'):
  abi=so.split('/')[-2]
  if abi in abis: z.write(so,'lib/%s/%s'%(abi,os.path.basename(so)))
z.close()
PY2
$BT/zipalign -f -p 4 $B/unsigned.apk $B/aligned.apk
OUT=build/newniverse-gallery.apk
$BT/apksigner sign --ks $KEYDIR/release.jks --ks-key-alias newniverse --ks-pass file:$KEYDIR/storepass --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out $OUT $B/aligned.apk
$BT/apksigner verify $OUT && ls -la $OUT
