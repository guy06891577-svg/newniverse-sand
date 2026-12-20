import kr.newniverse.sched.*;
import java.net.InetAddress;
import java.util.*;

public class SchedTest {
  static int pass = 0, fail = 0;

  static void check(String name, boolean cond, String detail){
    if(cond){ pass++; System.out.println("PASS " + name); }
    else { fail++; System.out.println("FAIL " + name + " :: " + detail); }
  }

  static long kst(int y, int m, int d, int h, int mi){
    Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
    c.clear();
    c.set(y, m - 1, d, h, mi, 0);
    return c.getTimeInMillis();
  }

  public static void main(String[] args) throws Exception {
    long now = kst(2026, 12, 20, 10, 0);

    // 1. 종이 청첩장 OCR
    {
      String ocr = "모시는 글\n신랑 김철수 · 신부 이영희\n2026년 12월 26일 토요일 오후 2시 30분\n장소: 안동 그랜드호텔 2층 그랜드볼룸";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("청첩장 날짜", "2026-12-26".equals(d.ymd()), d.ymd());
      check("청첩장 시간", d.hasTime && "14:30".equals(d.hm()), d.hm());
      check("청첩장 제목(신랑·신부)", "김철수·이영희 결혼식".equals(d.title), d.title);
      check("청첩장 장소", d.location.contains("안동 그랜드호텔"), d.location);
    }

    // 2. 종이 청첩장 하트 기호 제거 + 낮 12시 반
    {
      String ocr = "박민수 ♥ 최지연 결혼합니다\n2027. 01. 16 (토) 낮 12시 반\n서울 강남구 웨딩컨벤션 3층";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("청첩장2 날짜", "2027-01-16".equals(d.ymd()), d.ymd());
      check("청첩장2 낮 12시 반", d.hasTime && "12:30".equals(d.hm()), d.hm());
      check("청첩장2 제목(이모지 없음)", "박민수·최지연 결혼식".equals(d.title) && !d.title.contains("♥"), d.title);
      check("청첩장2 장소", d.location.contains("웨딩컨벤션"), d.location);
    }

    // 3. 가정통신문 — 신청 마감일 vs 실제 행사일 구분
    {
      String ocr = "[가정통신문]\n겨울 현장체험학습 안내\n신청 마감: 12월 22일\n행사 일시: 12월 29일(화) 오전 9시\n장소: 안동 하회마을\n준비물: 도시락";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("가정통신문 행사일 우선(마감일 제외)", "2026-12-29".equals(d.ymd()), d.ymd());
      check("가정통신문 오전 9시", d.hasTime && "09:00".equals(d.hm()), d.hm());
      check("가정통신문 제목", d.title.contains("현장체험학습"), d.title);
      check("가정통신문 장소", d.location.contains("안동 하회마을"), d.location);
    }

    // 4. 연도 없는 M월 D일: 45일 초과 과거 → 내년
    {
      String ocr = "학교 알림장\n새 학기 입학식 일시: 3월 2일 오전 10시";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("연도 없는 3월 2일(45일 초과 과거 → 내년 2027)", "2027-03-02".equals(d.ymd()), d.ymd());
    }

    // 5. 연도 없는 M월 D일: 45일 이내 과거 → 올해 유지
    {
      String ocr = "동창 모임 일시: 12월 1일 오후 6시";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("연도 없는 12월 1일(19일 전 → 올해 2026 유지)", "2026-12-01".equals(d.ymd()), d.ymd());
    }

    // 6. 연도 없는 M월 D일: 정확히 46일 전 (2026-11-04) → 내년
    {
      String ocr = "정기 행사 일시: 11월 4일";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("46일 전 11월 4일 → 내년 2027", "2027-11-04".equals(d.ymd()), d.ymd());
    }

    // 7. 연도 없는 M월 D일: 정확히 45일 전 (2026-11-05) → 올해 유지
    {
      String ocr = "정기 행사 일시: 11월 5일";
      SchedParser.Draft d = SchedParser.parseText(ocr, now, "photo");
      check("45일 전 11월 5일 → 올해 2026", "2026-11-05".equals(d.ymd()), d.ymd());
    }

    // 8. 모바일 청첩장 HTML (og:title + og:description)
    {
      String html = "<html><head>"
          + "<title>모바일 청첩장</title>"
          + "<meta property=\"og:title\" content=\"홍길동 ♥ 성춘향 결혼식에 초대합니다\">"
          + "<meta property=\"og:description\" content=\"2027년 1월 23일 토요일 오후 1시 · 안동 리첼호텔 3층\">"
          + "</head><body><div>축하해 주세요</div></body></html>";
      SchedParser.Draft d = SchedParser.parseHtml(html, "https://mcard.barunsoncard.com/c/abc", now);
      check("HTML OG 날짜", "2027-01-23".equals(d.ymd()), d.ymd());
      check("HTML OG 시간", d.hasTime && "13:00".equals(d.hm()), d.hm());
      check("HTML OG 제목", d.title.contains("홍길동") && d.title.contains("성춘향"), d.title);
      check("HTML OG 장소", d.location.contains("리첼호텔"), d.location);
      check("HTML OG jsOnlyFallback=false", !d.jsOnlyFallback, String.valueOf(d.jsOnlyFallback));
    }

    // 9. 모바일 청첩장 HTML (JSON-LD Event)
    {
      String html = "<html><head><title>초대장</title>"
          + "<script type=\"application/ld+json\">"
          + "{\"@type\":\"Event\",\"name\":\"이도령·춘향 결혼식\",\"startDate\":\"2027-02-14T14:00:00+09:00\",\"location\":{\"name\":\"대구 인터불고호텔\"}}"
          + "</script></head><body></body></html>";
      SchedParser.Draft d = SchedParser.parseHtml(html, "https://example.com/w/1", now);
      check("JSON-LD 날짜", "2027-02-14".equals(d.ymd()), d.ymd());
      check("JSON-LD 시간", d.hasTime && "14:00".equals(d.hm()), d.hm());
      check("JSON-LD 장소", d.location.contains("인터불고호텔"), d.location);
    }

    // 10. JS 전용 SPA 셸 HTML → jsOnlyFallback = true
    {
      String html = "<!doctype html><html><head><title>Mobile Card</title></head>"
          + "<body><div id=\"root\"></div><script src=\"/bundle.js\"></script></body></html>";
      SchedParser.Draft d = SchedParser.parseHtml(html, "https://mcard.example.com/spa", now);
      check("JS 전용 SPA 날짜 없음", !d.hasDate(), d.ymd());
      check("JS 전용 SPA fallback=true", d.jsOnlyFallback, String.valueOf(d.jsOnlyFallback));
    }

    // 11. SMS 모바일 청첩장 URL 추출
    {
      String u1 = SchedParser.extractInviteUrl("안녕하세요 결혼합니다 모바일 청첩장 보내드려요 https://mcard.barunsoncard.com/c/12345");
      check("SMS 바른손카드 청첩장 URL 추출", "https://mcard.barunsoncard.com/c/12345".equals(u1), u1);

      String u2 = SchedParser.extractInviteUrl("김철수·이영희 결혼식에 초대합니다 https://example.co.kr/invite/99");
      check("SMS 키워드+일반도메인 URL 추출", "https://example.co.kr/invite/99".equals(u2), u2);

      String u3 = SchedParser.extractInviteUrl("(광고) 웨딩 박람회 무료 초대장 https://mcard.example.com/ad 무료수신거부 080-1234-5678");
      check("SMS 광고 차단", u3.isEmpty(), u3);

      String u4 = SchedParser.extractInviteUrl("결혼식 모바일 청첩장 https://bit.ly/3abcde");
      check("SMS 단축URL 차단", u4.isEmpty(), u4);

      String u5 = SchedParser.extractInviteUrl("청첩장 확인 http://192.168.0.10/card.apk");
      check("SMS IP/APK 차단", u5.isEmpty(), u5);

      String u6 = SchedParser.extractInviteUrl("오늘 저녁에 만나자 https://naver.com");
      check("SMS 일반 링크 무시", u6.isEmpty(), u6);
    }

    // 12. SchedUrlFetch 안전 검사 (스킴 + 사설 IP 차단)
    {
      check("https 허용", SchedUrlFetch.isSafeUrl("https://mcard.barunsoncard.com/c/1"), "");
      check("http 허용", SchedUrlFetch.isSafeUrl("http://example.com/w"), "");
      check("file:// 차단", !SchedUrlFetch.isSafeUrl("file:///etc/passwd"), "");
      check("javascript: 차단", !SchedUrlFetch.isSafeUrl("javascript:alert(1)"), "");
      check("localhost 차단", !SchedUrlFetch.isSafeUrl("http://localhost:8080/a"), "");
      check("127.0.0.1 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("127.0.0.1")), "");
      check("10.0.0.1 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("10.0.0.1")), "");
      check("192.168.1.1 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("192.168.1.1")), "");
      check("172.16.0.1 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("172.16.0.1")), "");
      check("169.254.169.254 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("169.254.169.254")), "");
      check("100.64.0.1 CGNAT 차단", !SchedUrlFetch.isPublicAddress(InetAddress.getByName("100.64.0.1")), "");
      check("8.8.8.8 공인 IP 허용", SchedUrlFetch.isPublicAddress(InetAddress.getByName("8.8.8.8")), "");
    }

    System.out.println(pass + "/" + (pass + fail) + " 통과");
    if(fail > 0) System.exit(1);
  }
}
