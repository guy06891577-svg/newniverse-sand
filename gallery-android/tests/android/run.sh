#!/bin/bash
# 에뮬레이터(안드로이드 14, adb 연결 필요)에서 MediaData·MediaServer를 실제 MediaStore로 시험.
#  1) 시험 사진·영상을 /tmp/galmedia 에 만들고(미리 mkphotos 참고) adb push 한 뒤 미디어 스캔
#  2) ./build.sh 로 시험 APK 만들고 설치 → 권한 부여 → 실행 → logcat -s NVGALTEST 에서 PASS/FAIL 확인
set -e; cd "$(dirname "$0")"
APK=$(./build.sh | tail -1)
adb install -r -t "$APK"
for p in READ_MEDIA_IMAGES READ_MEDIA_VIDEO READ_MEDIA_VISUAL_USER_SELECTED; do adb shell pm grant kr.newniverse.gallerytest android.permission.$p; done
adb logcat -c; adb shell am start -n kr.newniverse.gallerytest/kr.newniverse.gallery.TestActivity
for i in $(seq 1 60); do adb logcat -d -s NVGALTEST:I | grep -q DONE && break; sleep 5; done
adb logcat -d -s NVGALTEST:I
