# 화면 시험 (Playwright · 목업만)
- `test_v49.py`: 버스 안정화(중계 서버는 목업 · 실제 공공데이터/중계 호출 0건), 한국어 읽기, 전원 창 결과 카드, 운전 모드 알림 접근·직접 읽기.
- 실행 환경: 원래는 `/workspace/nvtmp`(목업 경로 하드코딩)에서 `python3 -m http.server 18431`로 index.html을 띄우고 실행. `mocks/`는 그 목업 복사본.
- 안드로이드 단위 시험(Robolectric): `android/tests/robo/run.sh`.
