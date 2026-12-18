#!/bin/bash
# 뉴니버스 런처 APK 빌드 (Gradle 없이 SDK 도구로 직접)
#   ./build.sh basic       → 기본판 시험판 (전원 창 서비스 포함, 화면 끄기 접근성 없음)  build/newniverse-launcher-basic.apk
#   ./build.sh plus        → 추가판 시험판 (두 번 톡톡 화면 끄기 + 전원 창)            build/newniverse-launcher-plus.apk
#   ./build.sh basic play  → Play 스토어용 기본판 (전원 창 서비스 제외)
#   ./build.sh plus play   → Play 스토어용 추가판 (화면 끄기만, 전원 창 서비스 제외)
# 전원 창(v44b)은 시험 기능이다. 스토어에 올리려면 접근성 선언서를 내거나 위 play 인자로 이 서비스를 빼야 한다.
# 서명: 고정 릴리스 키 (~/.nv-release/release.jks, 비밀번호는 같은 폴더 storepass 파일). 저장소에 넣지 말 것.
set -e
cd "$(dirname "$0")"
FLAVOR=${1:-basic}
STORE=${2:-}
VC=66; VN=62-test-$FLAVOR
export JAVA_HOME=${JAVA_HOME:-$HOME/jdk}; export PATH=$JAVA_HOME/bin:$PATH
SDK=${ANDROID_HOME:-$HOME/android-sdk}; BT=$SDK/build-tools/34.0.0; JAR=$SDK/platforms/android-34/android.jar
KEYDIR=${NV_KEYDIR:-$HOME/.nv-release}
WEB=${NV_WEB:-..}
B=build/$FLAVOR
rm -rf $B && mkdir -p $B/gen/kr/newniverse/launcher $B/classes $B/dex $B/res
# 1) 웹 자산 복사
rm -rf assets/www && mkdir -p assets/www
cp $WEB/index.html $WEB/kcal.js $WEB/kcal-data.js assets/www/
cp -r $WEB/wallpapers assets/www/
cp -r $WEB/models assets/www/
# 2) 판별 설정
cp -r res/* $B/res/
if [ "$FLAVOR" = basic ]; then MAN0=AndroidManifest.basic.xml; BASIC=true
else MAN0=AndroidManifest.xml; BASIC=false; fi
# play 인자: 전원 창 접근성 서비스를 빼고 Flavor.POWER=false (스토어 출시용)
POWER=true
if [ "$STORE" = play ]; then POWER=false; fi
FIND=(find src -name '*.java')
if [ "$BASIC" = true ]; then FIND+=(! -name LockService.java); rm -f $B/res/xml/lock_service.xml; fi
if [ "$POWER" = false ]; then FIND+=(! -name PowerService.java); rm -f $B/res/xml/power_service.xml; fi
if [ ! "$(ls -A $B/res/xml 2>/dev/null)" ]; then rm -rf $B/res/xml; fi
SRC=$("${FIND[@]}")
cp "$MAN0" $B/AndroidManifest.xml
MAN=$B/AndroidManifest.xml
if [ "$POWER" = false ]; then
  python3 strip-power.py "$MAN"
fi
echo "package kr.newniverse.launcher; final class Flavor{ static final boolean BASIC=$BASIC; static final boolean POWER=$POWER; }" > $B/gen/kr/newniverse/launcher/Flavor.java
if [ ! -f "$KEYDIR/release.jks" ] || [ ! -f "$KEYDIR/storepass" ]; then
  echo "ERROR: release keystore missing at $KEYDIR (will not create a new one)" >&2
  exit 1
fi
# v60 QR 읽기용 ML Kit 바코드(17.3.0) + v62 쿠폰 유효기간 읽기용 ML Kit 한국어 OCR(16.0.1) 부품.
# 공통 부품 23개는 파일 이름으로 중복 제거해 한 번만 넣음.
#     NV_ABIS: 넣을 CPU 종류 (기본 arm64-v8a armeabi-v7a = 실제 폰. 에뮬레이터 시험은 x86_64 추가)
DEPS_QR=${NV_QR_DEPS:-$HOME/.nv-deps/mlkit-barcode}
DEPS_OCR=${NV_OCR_DEPS:-$HOME/.nv-deps/mlkit}
ABIS=${NV_ABIS:-"arm64-v8a armeabi-v7a"}
ls $DEPS_QR/barcode-scanning-17.3.0.aar >/dev/null 2>&1 || { echo "ML Kit 바코드 부품 없음: deps/fetch-deps.sh 먼저"; exit 1; }
ls $DEPS_OCR/text-recognition-korean-16.0.1.aar >/dev/null 2>&1 || { echo "ML Kit 한국어 OCR 부품 없음: phone-android/deps/fetch-deps.sh 먼저"; exit 1; }
mkdir -p $B/aar $B/libres $B/deps
for f in $DEPS_QR/*.aar $DEPS_QR/*.jar $DEPS_OCR/*.aar $DEPS_OCR/*.jar; do
  [ -f "$f" ] && ln -sf "$f" "$B/deps/$(basename "$f")"
done
LIBJARS=""; PKGS=""; LIBRES=""; ASSETS="-A assets"
for f in $B/deps/*.aar; do
  n=$(basename $f .aar); dd=$B/aar/$n; mkdir -p $dd; af=$(realpath "$f"); (cd $dd && unzip -oq "$af")
  [ -f $dd/classes.jar ] && LIBJARS="$LIBJARS:$dd/classes.jar"
  [ -d $dd/libs ] && for jj in $dd/libs/*.jar; do LIBJARS="$LIBJARS:$jj"; done
  p=$(python3 -c "import re;print(re.search(r'package=\"([^\"]+)\"',open('$dd/AndroidManifest.xml').read()).group(1))")
  if [ -d $dd/res ] && [ -n "$(ls -A $dd/res)" ]; then $BT/aapt2 compile --dir $dd/res -o $B/libres/$n.zip; LIBRES="$LIBRES $B/libres/$n.zip"; PKGS="$PKGS:$p"; fi
  [ -d $dd/assets ] && ASSETS="$ASSETS -A $dd/assets"
done
for f in $B/deps/*.jar; do LIBJARS="$LIBJARS:$f"; done
LIBJARS=${LIBJARS#:}; PKGS=${PKGS#:}
# 3) 리소스 컴파일/링크 (모델 파일은 압축하지 않음)
$BT/aapt2 compile --dir $B/res -o $B/res.zip
$BT/aapt2 link -o $B/base.apk -I $JAR --manifest $MAN $ASSETS --java $B/gen $LIBRES $B/res.zip --auto-add-overlay --extra-packages "$PKGS" \
  --no-compress-regex "(\.tflite|\.binarypb|\.bincfg|\.fb|\.pb|_model)$" --min-sdk-version 26 --target-sdk-version 34 --version-code $VC --version-name $VN --replace-version
# 4) 자바 → dex
javac -source 17 -target 17 -encoding UTF-8 -classpath $JAR:$LIBJARS -d $B/classes $SRC $(find $B/gen -name '*.java') >$B/javac.log 2>&1 || true
if grep -E "error:" $B/javac.log >/dev/null; then grep -E "error:|^src/" $B/javac.log | head -40; exit 1; fi
$BT/d8 --release --min-api 26 --lib $JAR --output $B/dex $(find $B/classes -name '*.class') ${LIBJARS//:/ } 2>&1 | grep -v "^Warning" || true
ls $B/dex/classes.dex >/dev/null
# 5) dex·네이티브 라이브러리 넣고 정렬·서명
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
if [ "$POWER" = false ]; then OUT=build/newniverse-launcher-$FLAVOR-play.apk; else OUT=build/newniverse-launcher-$FLAVOR.apk; fi
$BT/apksigner sign --ks $KEYDIR/release.jks --ks-key-alias newniverse --ks-pass file:$KEYDIR/storepass --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out $OUT $B/aligned.apk
$BT/apksigner verify $OUT && ls -la $OUT
