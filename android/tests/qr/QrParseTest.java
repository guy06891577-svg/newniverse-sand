package kr.newniverse.qr;

public class QrParseTest {
  static int n=0, bad=0;
  static void ok(String name, boolean v){ n++; if(!v){ bad++; System.out.println("FAIL "+name); } else System.out.println("PASS "+name); }
  static boolean has(QrParse.Result r, String part){ for(String w:r.warnings) if(w.contains(part)) return true; return false; }
  public static void main(String[] a){
    QrParse.Result r;
    // 주소
    r=QrParse.parse("https://www.andong.go.kr/portal/main.do");
    ok("https 주소 → url", r.kind.equals("url")&&r.url.equals("https://www.andong.go.kr/portal/main.do")&&r.host.equals("www.andong.go.kr"));
    ok("https 주소 → 경고 없음", r.warnings.isEmpty());
    ok("주소는 전체를 보여 줌", r.main.equals("https://www.andong.go.kr/portal/main.do"));
    r=QrParse.parse("http://example.com/a?b=1");
    ok("http 주소 → https 아님 경고", r.kind.equals("url")&&has(r,"https")&&r.url.startsWith("http://"));
    r=QrParse.parse("HTTPS://Example.COM/");
    ok("대문자 HTTPS도 https", r.kind.equals("url")&&r.warnings.isEmpty());
    r=QrParse.parse("https://bit.ly/3xyz");
    ok("줄인 주소 bit.ly → 경고", r.kind.equals("url")&&has(r,"줄인 주소"));
    r=QrParse.parse("https://naver.me/abc");
    ok("줄인 주소 naver.me → 경고", has(r,"줄인 주소"));
    r=QrParse.parse("http://me2.do/x");
    ok("http + 줄인 주소 → 경고 둘", r.warnings.size()==2);
    r=QrParse.parse("https://notbit.ly.example.com/");
    ok("비슷한 이름 notbit.ly.example.com 은 줄인 주소 아님", !has(r,"줄인 주소"));
    r=QrParse.parse("www.example.com/page");
    ok("www. 로 시작 → https 붙여 url", r.kind.equals("url")&&r.url.equals("https://www.example.com/page"));
    r=QrParse.parse("https://good.com@evil.example/login");
    ok("@ 속임 주소 → 경고", has(r,"@"));
    r=QrParse.parse("https://xn--80ak6aa92e.com/");
    ok("punycode → 경고", has(r,"외국 글자"));
    r=QrParse.parse("javascript:alert(1)");
    ok("javascript: → 글자, 열 수 없음", r.kind.equals("text")&&r.url.isEmpty()&&!r.warnings.isEmpty());
    r=QrParse.parse("intent://scan/#Intent;end");
    ok("intent: → 글자, 열 수 없음", r.kind.equals("text")&&r.url.isEmpty());
    // 와이파이
    r=QrParse.parse("WIFI:T:WPA;S:Andong_Cafe;P:abcd1234;H:false;;");
    ok("와이파이 → wifi", r.kind.equals("wifi")&&r.ssid.equals("Andong_Cafe")&&r.password.equals("abcd1234")&&r.authLabel.equals("WPA/WPA2")&&!r.hidden);
    r=QrParse.parse("WIFI:S:My\\;Net;T:WPA;P:p\\:a\\\\ss;;");
    ok("와이파이 이스케이프 처리\\", r.ssid.equals("My;Net")&&r.password.equals("p:a\\ss"));
    r=QrParse.parse("WIFI:T:nopass;S:FreeWifi;;");
    ok("와이파이 비밀번호 없음", r.kind.equals("wifi")&&r.password.isEmpty()&&r.authLabel.equals("비밀번호 없음")&&has(r,"비밀번호가 없는"));
    r=QrParse.parse("WIFI:S:\"Quoted;Name\";T:WEP;P:12345;H:true;;");
    ok("와이파이 따옴표 이름·WEP·숨김", r.ssid.equals("Quoted;Name")&&r.authLabel.equals("WEP")&&r.hidden);
    r=QrParse.parse("wifi:t:wpa2;s:lower;;");
    ok("소문자 wifi 칸", r.kind.equals("wifi")&&r.ssid.equals("lower"));
    r=QrParse.parse("WIFI:T:SAE;S:New;P:pw12345678;;");
    ok("WPA3(SAE)", r.authLabel.equals("WPA3"));
    boolean secret=false; for(QrParse.Field f:r.fields) if(f.label.equals("비밀번호")&&f.secret) secret=true;
    ok("비밀번호 칸은 가림 표시", secret);
    // 전화
    r=QrParse.parse("tel:010-1234-5678");
    ok("tel: → 전화번호", r.kind.equals("tel")&&r.phone.equals("010-1234-5678"));
    r=QrParse.parse("TEL:+82 54 123 4567");
    ok("TEL: 대문자", r.kind.equals("tel")&&r.phone.equals("+82 54 123 4567"));
    r=QrParse.parse("054-123-4567");
    ok("숫자만 있는 전화번호 모양 → tel", r.kind.equals("tel"));
    r=QrParse.parse("2026");
    ok("짧은 숫자 → 글자", r.kind.equals("text"));
    // 문자 · 메일
    r=QrParse.parse("SMSTO:01011112222:안녕하세요");
    ok("SMSTO → 문자", r.kind.equals("sms")&&r.phone.equals("01011112222")&&r.body.equals("안녕하세요"));
    r=QrParse.parse("sms:01011112222?body=hello%20there");
    ok("sms:?body= → 문자", r.kind.equals("sms")&&r.body.equals("hello there"));
    r=QrParse.parse("mailto:a@b.kr?subject=%EC%95%88%EB%85%95&body=x");
    ok("mailto → 이메일", r.kind.equals("email")&&r.email.equals("a@b.kr")&&r.subject.equals("안녕")&&r.body.equals("x"));
    // 위치 · 명함
    r=QrParse.parse("geo:36.5,128.7");
    ok("geo → 위치", r.kind.equals("geo")&&r.lat.equals("36.5")&&r.lng.equals("128.7"));
    r=QrParse.parse("BEGIN:VCARD\nVERSION:3.0\nFN:홍길동\nTEL:010-0000-1111\nEMAIL:h@example.com\nEND:VCARD");
    ok("VCARD → 연락처", r.kind.equals("contact")&&r.main.equals("홍길동")&&r.phone.equals("010-0000-1111")&&r.email.equals("h@example.com"));
    r=QrParse.parse("MECARD:N:김,철수;TEL:01022223333;;");
    ok("MECARD → 연락처", r.kind.equals("contact")&&r.main.equals("김 철수")&&r.phone.equals("01022223333"));
    // 글자
    r=QrParse.parse("안녕하세요 뉴니버스입니다");
    ok("보통 글자 → text", r.kind.equals("text")&&r.main.equals("안녕하세요 뉴니버스입니다")&&r.warnings.isEmpty());
    r=QrParse.parse("12:30 약속");
    ok("숫자:숫자 글자 → text", r.kind.equals("text"));
    r=QrParse.parse("");
    ok("빈 내용", r.kind.equals("text"));
    r=QrParse.parse(null);
    ok("null", r.kind.equals("text"));
    // ---- v61/갤러리 v4: 앱 전용 연결 ----
    r=QrParse.parse("bambulab://bbl/activity/scan?scanId=abc123");
    ok("bambulab:// → 앱 연결", r.kind.equals("app")&&r.appUri.equals("bambulab://bbl/activity/scan?scanId=abc123")&&r.scheme.equals("bambulab")&&r.url.isEmpty());
    ok("앱 연결은 원래 글자를 보여 줌", r.main.equals("bambulab://bbl/activity/scan?scanId=abc123")&&r.title.equals("앱 연결"));
    r=QrParse.parse("BAMBULAB://bbl/x");
    ok("대문자 scheme 앱 연결", r.kind.equals("app")&&r.scheme.equals("bambulab"));
    r=QrParse.parse("kakaotalk://settings");
    ok("kakaotalk:// → 앱 연결", r.kind.equals("app"));
    r=QrParse.parse("my-app.v2+x://open/1");
    ok("scheme 에 + - . 있어도 앱 연결", r.kind.equals("app")&&r.scheme.equals("my-app.v2+x"));
    r=QrParse.parse("verylongschemename://x");
    ok("12자 넘는 scheme 도 앱 연결", r.kind.equals("app"));
    r=QrParse.parse("  bambulab://bbl/y  ");
    ok("앞뒤 빈칸 있는 앱 연결", r.kind.equals("app")&&r.appUri.equals("bambulab://bbl/y"));
    r=QrParse.parse("bambulab://");
    ok("scheme 만 있고 내용 없음 → 글자", r.kind.equals("text")&&r.appUri.isEmpty());
    r=QrParse.parse("bambulab://a b");
    ok("가운데 빈칸 있는 앱 연결 모양 → 글자", r.kind.equals("text")&&r.appUri.isEmpty());
    r=QrParse.parse("memo: 장보기");
    ok("「://」 없는 콜론 글자 → 글자", r.kind.equals("text")&&r.appUri.isEmpty());
    r=QrParse.parse("Note:// 회의 내용");
    ok("빈칸 있는 「://」 글자 → 글자", r.kind.equals("text"));
    // ---- 위험한 연결은 계속 글자 ----
    for(String d:new String[]{"javascript://x/%0aalert(1)","JAVASCRIPT://x","intent://scan/#Intent;scheme=https;end","Intent://a","file:///sdcard/a.txt","data://text/html,x","data:text/html,<b>x</b>",
        "content://media/external/images/1","market://details?id=x","ftp://example.com/a","android-app://com.x/https/x","about://x","blob://x","chrome://settings","ws://x"}){
      r=QrParse.parse(d);
      ok("위험 연결 막음: "+d, r.kind.equals("text")&&r.appUri.isEmpty()&&r.url.isEmpty()&&!r.warnings.isEmpty());
    }
    r=QrParse.parse("file:///sdcard/a.txt");
    ok("file: 은 조심 안내", has(r,"인터넷 주소가 아닌 연결"));
    // ---- 앞부분 없는 주소 ----
    r=QrParse.parse("naver.com");
    ok("naver.com → 인터넷 주소 (https 붙임)", r.kind.equals("url")&&r.url.equals("https://naver.com")&&r.host.equals("naver.com")&&r.main.equals("https://naver.com"));
    r=QrParse.parse("example.co.kr/path");
    ok("example.co.kr/path → 인터넷 주소", r.kind.equals("url")&&r.url.equals("https://example.co.kr/path")&&r.host.equals("example.co.kr"));
    r=QrParse.parse("NAVER.COM/A");
    ok("대문자 도메인 → 인터넷 주소", r.kind.equals("url")&&r.host.equals("naver.com"));
    r=QrParse.parse("m.blog.naver.com/abc?x=1#top");
    ok("하위 도메인·물음표·# → 인터넷 주소", r.kind.equals("url")&&r.host.equals("m.blog.naver.com"));
    r=QrParse.parse("example.com:8443/a");
    ok("포트 있는 도메인 → 인터넷 주소", r.kind.equals("url"));
    r=QrParse.parse("bit.ly/3xyz");
    ok("앞부분 없는 줄인 주소 → 인터넷 주소 + 줄인 주소 경고", r.kind.equals("url")&&has(r,"줄인 주소"));
    r=QrParse.parse("andong.go.kr");
    ok("go.kr → 인터넷 주소", r.kind.equals("url"));
    // ---- 오탐 방지 ----
    for(String t:new String[]{"안녕하세요. 반갑습니다","hello.world 입니다","3.14","12.5","v1.2","2026.12.17","사진.jpg","문서.pdf","readme.md.txt","abc.qq","example.","...","a..com",
        "-a.com",".com","com","010.1234","1,000원","회의 12.3","naver.com 에서 보기","user@naver.com","etc.","Mr.Kim","e.g.this"}){
      r=QrParse.parse(t);
      ok("주소 아님: "+t, !r.kind.equals("url")&&!r.kind.equals("app"));
    }
    r=QrParse.parse("3.14159");
    ok("소수점 숫자 → 글자", r.kind.equals("text"));
    r=QrParse.parse("사진.jpg");
    ok("파일 이름 → 글자", r.kind.equals("text"));
    r=QrParse.parse("054-123-4567");
    ok("전화번호는 그대로 전화번호", r.kind.equals("tel"));
    // JSON 에 앱 연결 값이 새 필드로 깨지지 않음
    String ja=QrParse.toJson(QrParse.parse("bambulab://bbl/x"));
    ok("JSON kind app", ja.contains("\"kind\":\"app\""));
    // JSON
    String j=QrParse.toJson(QrParse.parse("https://a.b/\"x\"<script>"));
    ok("JSON 따옴표·꺾쇠 처리", j.contains("\\\"x\\\"")&&!j.contains("<script>")&&j.contains("\"kind\":\"url\""));
    System.out.println(n-bad+"/"+n+" 통과");
    System.exit(bad==0?0:1);
  }
}
