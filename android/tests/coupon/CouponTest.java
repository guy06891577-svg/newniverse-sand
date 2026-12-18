package kr.newniverse.coupon;

import java.io.File;
import java.nio.file.Files;
import java.util.*;

public final class CouponTest {
  static int pass = 0, fail = 0;

  static void ok(String name, boolean cond, Object got){
    if(cond){ pass++; System.out.println("PASS " + name); }
    else { fail++; System.out.println("FAIL " + name + " -> " + got); }
  }

  static CouponParser.Line ln(String t, int h, int y){ return new CouponParser.Line(t, h, y, 0); }

  static long localNoon(int y, int m, int d){
    Calendar c = Calendar.getInstance();
    c.clear();
    c.set(y, m - 1, d, 12, 0, 0);
    return c.getTimeInMillis();
  }

  public static void main(String[] args) throws Exception {
    // 1. 기본 날짜 형식들
    ok("점 구분 YYYY.MM.DD", "2026-12-31".equals(CouponParser.parse(List.of(ln("유효기간 2026.12.31", 30, 100))).expiry), null);
    ok("하이픈 구분 YYYY-MM-DD", "2026-12-31".equals(CouponParser.parse(List.of(ln("만료일: 2026-12-31", 30, 100))).expiry), null);
    ok("슬래시 구분 YYYY/MM/DD", "2026-12-31".equals(CouponParser.parse(List.of(ln("사용기한 2026/12/31", 30, 100))).expiry), null);
    ok("한글 날짜 YYYY년 MM월 DD일", "2026-12-31".equals(CouponParser.parse(List.of(ln("2026년 12월 31일까지", 30, 100))).expiry), null);
    ok("2자리 연도 YY.MM.DD", "2026-12-31".equals(CouponParser.parse(List.of(ln("유효기간 26.12.31", 30, 100))).expiry), null);
    ok("물결표 앞 ~2026.12.31", "2026-12-31".equals(CouponParser.parse(List.of(ln("~2026.12.31", 30, 100))).expiry), null);
    ok("띄어쓰기 날짜 2026. 1. 5", "2026-01-05".equals(CouponParser.parse(List.of(ln("사용기간 2026. 1. 5", 30, 100))).expiry), null);

    // 2. 직전 줄에 유효기간 키워드
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(ln("유효기간", 26, 200), ln("2027.03.15", 30, 240)));
      ok("직전 줄 유효기간 인식", "2027-03-15".equals(p.expiry) && !p.ambiguous, p.expiry + "/" + p.ambiguous);
    }

    // 3. 발행일/구매일 제외 + 유효기간 우선
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(
          ln("발행일 2026.01.10", 24, 100),
          ln("유효기간 2026.04.10", 24, 140)
      ));
      ok("발행일 제외·유효기간 선택", "2026-04-10".equals(p.expiry) && !p.ambiguous, p.expiry);
    }
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(
          ln("구매일 2026.05.01 / 만료일 2026.08.01", 24, 100)
      ));
      ok("같은 줄 구매일/만료일 구분", "2026-08-01".equals(p.expiry) && !p.ambiguous, p.expiry);
    }
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(
          ln("주문일 2026.12.01", 24, 100),
          ln("결제일 2026.12.01", 24, 130)
      ));
      ok("제외 키워드 날짜만 있으면 빈 값", p.expiry.isEmpty(), p.expiry);
    }

    // 4. 기간 A ~ B 는 끝날 B
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(ln("사용기간 2026.01.01 ~ 2026.12.31", 26, 100)));
      ok("기간 A~B 끝날 선택", "2026-12-31".equals(p.expiry) && !p.ambiguous, p.expiry);
    }
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(ln("2026.02.01~26.05.31", 26, 100)));
      ok("키워드 없는 기간 A~B 끝날 선택", "2026-05-31".equals(p.expiry) && !p.ambiguous, p.expiry);
    }

    // 5. OCR 오인식 보정 (O→0, l/I→1)
    ok("OCR O→0 보정", "2026-10-05".equals(CouponParser.parse(List.of(ln("유효기간 2O26.1O.O5", 26, 100))).expiry), null);
    ok("OCR l/I→1 보정", "2026-12-31".equals(CouponParser.parse(List.of(ln("만료일 2026.l2.3I", 26, 100))).expiry), null);
    ok("OCR 한글 날짜 보정", "2026-12-31".equals(CouponParser.parse(List.of(ln("2o26년 l2월 31일까지", 26, 100))).expiry), null);

    // 6. 표시 말 없는 날짜 2개 → 늦은 날짜 + ambiguous=true
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(ln("2026.03.01", 24, 100), ln("2026.09.30", 24, 140)));
      ok("무표시 날짜 2개 → 늦은 날 + 확인 표시", "2026-09-30".equals(p.expiry) && p.ambiguous, p.expiry + "/" + p.ambiguous);
    }

    // 7. 잘못된 날짜·바코드 숫자 거르기 + 윤년
    ok("2월 30일 거부", CouponParser.parse(List.of(ln("유효기간 2026.02.30", 24, 100))).expiry.isEmpty(), null);
    ok("윤년 2028.02.29 허용", "2028-02-29".equals(CouponParser.parse(List.of(ln("유효기간 2028.02.29", 24, 100))).expiry), null);
    ok("바코드 숫자 날짜 오인식 안 함", CouponParser.parse(List.of(ln("1234-5678-9012", 24, 100))).expiry.isEmpty(), null);
    ok("날짜 없으면 빈 문자열", CouponParser.parse(List.of(ln("스타벅스 아메리카노", 48, 100))).expiry.isEmpty(), null);

    // 8. 상품명 추출 (가장 큰 글자 줄, 노이즈 제외)
    {
      CouponParser.Parsed p = CouponParser.parse(List.of(
          ln("카카오톡 선물하기", 40, 20),
          ln("아이스 카페 아메리카노 T", 54, 120),
          ln("9004 1234 5678", 32, 260),
          ln("유효기간 2026.12.31", 28, 320),
          ln("일부 매장에서는 사용이 불가합니다.", 22, 400)
      ));
      ok("상품명 가장 큰 줄 추출", "아이스 카페 아메리카노 T".equals(p.title), p.title);
      ok("상품명과 유효기간 동시 추출", "2026-12-31".equals(p.expiry), p.expiry);
    }

    // 9. daysLeft & ddayLabel
    {
      long now = localNoon(2026, 12, 18);
      ok("daysLeft 당일=0", Integer.valueOf(0).equals(CouponParser.daysLeft("2026-12-18", now)), CouponParser.daysLeft("2026-12-18", now));
      ok("daysLeft 내일=1", Integer.valueOf(1).equals(CouponParser.daysLeft("2026-12-19", now)), CouponParser.daysLeft("2026-12-19", now));
      ok("daysLeft 7일후=7", Integer.valueOf(7).equals(CouponParser.daysLeft("2026-12-25", now)), CouponParser.daysLeft("2026-12-25", now));
      ok("daysLeft 어제=-1", Integer.valueOf(-1).equals(CouponParser.daysLeft("2026-12-17", now)), CouponParser.daysLeft("2026-12-17", now));
      ok("ddayLabel 표기", "오늘 만료".equals(CouponParser.ddayLabel(0)) && "D-7".equals(CouponParser.ddayLabel(7)) && "만료됨".equals(CouponParser.ddayLabel(-2)) && "기한 없음".equals(CouponParser.ddayLabel(null)), null);
    }

    // 10. CouponStore 저장·불러오기·정렬·사용완료/되돌리기·삭제·홈카드
    File tmpDir = Files.createTempDirectory("nv-coupon-test").toFile();
    try{
      CouponStore st = new CouponStore(tmpDir);
      st.imgDir.mkdirs();
      File img1 = new File(st.imgDir, "a1.jpg");
      Files.writeString(img1.toPath(), "fakejpg");

      long now = localNoon(2026, 12, 18);
      ok("쿠폰 저장 1 (내일 만료)", st.upsert(new CouponStore.Coupon("id1", "스타벅스\t아메리카노", "2026-12-19", "123456789012", BarcodeDraw.FORMAT_CODE_128, "a1.jpg", false, now - 1000, 0)), null);
      ok("쿠폰 저장 2 (5일 남음)", st.upsert(new CouponStore.Coupon("id2", "배스킨라빈스 파인트", "2026-12-23", "987654321098", BarcodeDraw.FORMAT_CODE_128, "", false, now - 500, 0)), null);
      ok("쿠폰 저장 3 (기한 없음)", st.upsert(new CouponStore.Coupon("id3", "동네 카페 쿠폰", "", "", 0, "", false, now, 0)), null);
      ok("쿠폰 저장 4 (30일 남음)", st.upsert(new CouponStore.Coupon("id4", "CU 5천원권", "2027-01-17", "111122223333", BarcodeDraw.FORMAT_CODE_128, "", false, now - 2000, 0)), null);
      ok("쿠폰 저장 5 (이미 만료)", st.upsert(new CouponStore.Coupon("id5", "지난 쿠폰", "2026-12-10", "000011112222", BarcodeDraw.FORMAT_CODE_128, "", false, now - 3000, 0)), null);

      // 다시 불러오기 검증
      CouponStore st2 = new CouponStore(tmpDir);
      ok("TSV 재로딩 개수=5", st2.list().size() == 5, st2.list().size());
      ok("탭 이스케이프 정리 확인", "스타벅스 아메리카노".equals(st2.get("id1").title), st2.get("id1").title);
      ok("임시 파일 남지 않음", !new File(tmpDir, "coupons.tsv.tmp").exists(), null);

      // 정렬: 만료일 오름차순 → 기한 없음
      List<CouponStore.Coupon> ordered = st2.list();
      ok("목록 정렬 순서(기한 임박순 → 기한 없음)",
          "id5".equals(ordered.get(0).id) && "id1".equals(ordered.get(1).id) && "id2".equals(ordered.get(2).id)
              && "id4".equals(ordered.get(3).id) && "id3".equals(ordered.get(4).id),
          ordered.stream().map(x -> x.id).toList());

      // 홈 카드: 0~1일=1.9, 2~7일=2.4, 8일+ 및 만료 제외
      List<CouponStore.HomeCard> hc = st2.upcomingForHome(now);
      ok("홈 카드 2건 필터링(id1=1.9, id2=2.4)",
          hc.size() == 2 && "id1".equals(hc.get(0).coupon.id) && hc.get(0).priority == 1.9
              && "id2".equals(hc.get(1).coupon.id) && hc.get(1).priority == 2.4,
          hc.size());
      String hcJson = st2.homeCardsJson(now);
      ok("홈 카드 JSON 필드 포함", hcJson.contains("\"id\":\"id1\"") && hcJson.contains("\"p\":1.9") && hcJson.contains("\"p\":2.4"), hcJson);

      // 사용 완료 → 하단 이동 + 홈 카드 제외 + 되돌리기
      st2.setUsed("id1", true, now);
      List<CouponStore.Coupon> afterUsed = st2.list();
      ok("사용 완료 시 목록 맨 아래로", "id1".equals(afterUsed.get(afterUsed.size() - 1).id) && afterUsed.get(afterUsed.size() - 1).used, null);
      ok("사용 완료 쿠폰 홈 카드 제외", st2.upcomingForHome(now).size() == 1 && "id2".equals(st2.upcomingForHome(now).get(0).coupon.id), null);
      st2.setUsed("id1", false, now);
      ok("사용 완료 되돌리기", !st2.get("id1").used && st2.upcomingForHome(now).size() == 2, null);

      // 경로 탈출 방지
      st2.upsert(new CouponStore.Coupon("bad", "테스트", "", "", 0, "../secret.txt", false, now, 0));
      ok("이미지 파일명 경로 탈출 차단", st2.get("bad").imageFile.isEmpty(), st2.get("bad").imageFile);

      // 삭제 시 사본 파일도 삭제
      st2.delete("id1");
      ok("삭제 시 목록과 이미지 사본 함께 제거", st2.get("id1") == null && !img1.exists(), img1.exists());
    }finally{
      deleteRec(tmpDir);
    }

    // 11. BarcodeDraw 인코더 검증
    ok("CODE_128 숫자(Code C) 생성", BarcodeDraw.encode1D("900412345678", BarcodeDraw.FORMAT_CODE_128) != null, null);
    ok("CODE_128 영숫자(Code B) 생성", BarcodeDraw.encode1D("AB12-CD34", BarcodeDraw.FORMAT_CODE_128) != null, null);
    ok("EAN_13 정상 체크섬 생성", BarcodeDraw.encode1D("8801234567893", BarcodeDraw.FORMAT_EAN_13) != null, null);
    ok("EAN_13 잘못된 체크섬 거부", BarcodeDraw.encode1D("8801234567890", BarcodeDraw.FORMAT_EAN_13) == null, null);
    ok("EAN_8 정상 체크섬 생성", BarcodeDraw.encode1D("96385074", BarcodeDraw.FORMAT_EAN_8) != null, null);
    ok("CODE_39 생성", BarcodeDraw.encode1D("COUPON-2026", BarcodeDraw.FORMAT_CODE_39) != null, null);
    ok("ITF 짝수 숫자 생성 / 홀수 거부",
        BarcodeDraw.encode1D("12345678", BarcodeDraw.FORMAT_ITF) != null && BarcodeDraw.encode1D("1234567", BarcodeDraw.FORMAT_ITF) == null, null);
    ok("QR_CODE는 1D null(원본 사진 폴백)", BarcodeDraw.encode1D("https://example.com", BarcodeDraw.FORMAT_QR_CODE) == null, null);
    ok("바코드 숫자 4자리 띄어쓰기", "9004 1234 5678".equals(BarcodeDraw.formatDigits("900412345678")), BarcodeDraw.formatDigits("900412345678"));

    System.out.println("RESULT: " + pass + " passed, " + fail + " failed");
    if(fail > 0) System.exit(1);
  }

  static void deleteRec(File f){
    if(f.isDirectory()){
      File[] cs = f.listFiles();
      if(cs != null) for(File c : cs) deleteRec(c);
    }
    f.delete();
  }
}
