package kr.newniverse.coupon;

import java.util.*;
import java.util.regex.*;

/**
 * 한국 기프티콘·쿠폰 OCR 글자 줄에서 유효기간과 상품명을 뽑아요. 순수 자바(JVM 시험 가능).
 * 인터넷 사용 없음.
 */
public final class CouponParser {
  private CouponParser(){}

  public static final class Line {
    public final String text;
    public final int height, y, x;
    public Line(String text, int height, int y, int x){
      this.text = text == null ? "" : text.trim();
      this.height = height; this.y = y; this.x = x;
    }
  }

  public static final class Parsed {
    public final String title;
    public final String expiry;        // YYYY-MM-DD 또는 ""
    public final boolean ambiguous;    // 표시 말 없이 날짜가 여러 개라 가장 늦은 날을 고른 경우
    public final String rawDateLine;
    public Parsed(String title, String expiry, boolean ambiguous, String rawDateLine){
      this.title = title == null ? "" : title;
      this.expiry = expiry == null ? "" : expiry;
      this.ambiguous = ambiguous;
      this.rawDateLine = rawDateLine == null ? "" : rawDateLine;
    }
  }

  static final class DateHit {
    final String ymd;
    final int y, m, d;
    final int score;      // 높을수록 유효기간일 가능성이 큼
    final boolean excluded;
    final boolean rangeEnd;
    final String line;
    DateHit(String ymd, int y, int m, int d, int score, boolean excluded, boolean rangeEnd, String line){
      this.ymd = ymd; this.y = y; this.m = m; this.d = d;
      this.score = score; this.excluded = excluded; this.rangeEnd = rangeEnd; this.line = line;
    }
  }

  // 유효기간을 가리키는 말
  static final Pattern EXPIRY_KW = Pattern.compile(
      "유효\\s*기간|유효\\s*기한|만료\\s*일|만료\\s*기한|만료|사용\\s*기한|사용\\s*기간|교환\\s*기간|교환\\s*기한|이용\\s*기간|이용\\s*기한|까지");
  // 발행·구매일처럼 제외해야 할 말
  static final Pattern EXCLUDE_KW = Pattern.compile(
      "발행\\s*일|발급\\s*일|구매\\s*일|주문\\s*일|결제\\s*일|선물\\s*일|전송\\s*일|수신\\s*일|구입\\s*일|구입\\s*날짜|구매\\s*날짜");

  // 숫자+OCR 오인식 문자(O/o→0, I/l/|→1)를 포함한 날짜 패턴
  // 1) YYYY.MM.DD / YYYY-MM-DD / YYYY/MM/DD / YY.MM.DD (앞뒤가 숫자가 아니어야 바코드 숫자와 안 겹침)
  static final String D = "[0-9OoIl|]";
  static final Pattern P_SEP = Pattern.compile(
      "(?<![0-9])(" + D + "{2,4})\\\s*[.\\-/]\\\s*(" + D + "{1,2})\\\s*[.\\-/]\\\s*(" + D + "{1,2})(?![0-9])");
  // 2) YYYY년 MM월 DD일 / YY년 MM월 DD일
  static final Pattern P_KOR = Pattern.compile(
      "(?<![0-9])(" + D + "{2,4})\\\s*년\\\s*(" + D + "{1,2})\\\s*월\\\s*(" + D + "{1,2})\\\s*일?");

  // 상품명 후보에서 뺄 안내·헤더 문구
  static final Pattern TITLE_NOISE = Pattern.compile(
      "^(카카오톡\\s*선물하기|선물하기|기프티콘|모바일\\s*교환권|모바일\\s*상품권|모바일\\s*쿠폰|교환권|상품권|쿠폰|바코드|유효기간|만료일|사용기한|사용기간|교환처|사용처|주문번호|쿠폰번호|바코드번호|사용안내|유의사항|안내사항|저장|공유|닫기|선물함|결제|할인쿠폰).*$");

  public static Parsed parse(List<Line> lines){
    if(lines == null || lines.isEmpty()) return new Parsed("", "", false, "");
    List<Line> sorted = new ArrayList<>(lines);
    sorted.sort((a, b) -> a.y != b.y ? Integer.compare(a.y, b.y) : Integer.compare(a.x, b.x));

    List<DateHit> hits = new ArrayList<>();
    for(int i = 0; i < sorted.size(); i++){
      String cur = sorted.get(i).text;
      if(cur.isEmpty()) continue;
      String prev = i > 0 ? sorted.get(i - 1).text : "";
      boolean prevHasExp = EXPIRY_KW.matcher(prev).find() && findDates(prev).isEmpty();
      boolean prevHasExc = EXCLUDE_KW.matcher(prev).find() && findDates(prev).isEmpty();

      List<RawDate> found = findDates(cur);
      if(found.isEmpty()) continue;

      // 한 줄에 날짜가 2개이고 사이에 ~ 또는 - 가 있으면 기간(A ~ B) → 끝날 B가 유효기간
      boolean isRange = false;
      if(found.size() >= 2){
        String between = cur.substring(found.get(0).end, found.get(1).start);
        if(between.contains("~") || between.contains("∼") || between.contains("〜") || between.trim().equals("-") || between.contains("부터")){
          isRange = true;
        }
      }

      for(int j = 0; j < found.size(); j++){
        RawDate rd = found.get(j);
        boolean rangeStart = isRange && j == 0;
        boolean rangeEnd = isRange && j == 1;

        // 날짜 앞뒤 문맥 (같은 줄에서 이 날짜 근처 + 직전 줄)
        String before = cur.substring(Math.max(0, rd.start - 20), rd.start);
        String after = cur.substring(rd.end, Math.min(cur.length(), rd.end + 12));
        boolean tildeBefore = before.trim().endsWith("~") || before.trim().endsWith("∼") || before.trim().endsWith("〜");
        boolean untilAfter = after.contains("까지");

        boolean lineExp = EXPIRY_KW.matcher(cur).find();
        boolean lineExc = EXCLUDE_KW.matcher(cur).find();
        boolean localExp = EXPIRY_KW.matcher(before).find() || untilAfter || tildeBefore;
        boolean localExc = EXCLUDE_KW.matcher(before).find();

        // 같은 줄에 발행일과 유효기간이 둘 다 있을 때는 각 날짜 바로 앞 문맥을 우선
        boolean isExc;
        boolean isExp;
        if(rangeEnd){
          isExp = true;
          isExc = false;
        }else if(rangeStart){
          isExp = false;
          isExc = true; // 기간의 시작일은 만료일이 아님
        }else if(localExp && !localExc){
          isExp = true; isExc = false;
        }else if(localExc && !localExp){
          isExp = false; isExc = true;
        }else if(lineExp && !lineExc){
          isExp = true; isExc = false;
        }else if(lineExc && !lineExp){
          isExp = false; isExc = true;
        }else if(prevHasExp && !prevHasExc){
          isExp = true; isExc = false;
        }else if(prevHasExc && !prevHasExp){
          isExp = false; isExc = true;
        }else{
          isExp = false; isExc = false;
        }

        int sc = 0;
        if(rangeEnd) sc += 30;
        if(isExp) sc += 20;
        if(untilAfter || tildeBefore) sc += 10;
        if(isExc) sc -= 50;

        hits.add(new DateHit(rd.ymd, rd.y, rd.m, rd.d, sc, isExc, rangeEnd, cur));
      }
    }

    String chosenExpiry = "";
    String chosenLine = "";
    boolean ambiguous = false;

    if(!hits.isEmpty()){
      // 1) 유효기간 표시가 있거나 기간 끝날인 후보 우선
      List<DateHit> priority = new ArrayList<>();
      for(DateHit h : hits) if(!h.excluded && h.score > 0) priority.add(h);

      if(!priority.isEmpty()){
        // 점수가 높은 그룹 중 가장 늦은 날짜
        int maxSc = Integer.MIN_VALUE;
        for(DateHit h : priority) if(h.score > maxSc) maxSc = h.score;
        DateHit best = null;
        for(DateHit h : priority){
          if(h.score == maxSc){
            if(best == null || h.ymd.compareTo(best.ymd) > 0) best = h;
          }
        }
        if(best != null){ chosenExpiry = best.ymd; chosenLine = best.line; }
      }else{
        // 2) 제외 키워드가 없는 일반 날짜 후보
        LinkedHashMap<String, DateHit> uniq = new LinkedHashMap<>();
        for(DateHit h : hits){
          if(!h.excluded && !uniq.containsKey(h.ymd)) uniq.put(h.ymd, h);
        }
        if(!uniq.isEmpty()){
          DateHit latest = null;
          for(DateHit h : uniq.values()){
            if(latest == null || h.ymd.compareTo(latest.ymd) > 0) latest = h;
          }
          chosenExpiry = latest.ymd;
          chosenLine = latest.line;
          if(uniq.size() >= 2) ambiguous = true;
        }
      }
    }

    String title = extractTitle(sorted);
    return new Parsed(title, chosenExpiry, ambiguous, chosenLine);
  }

  static final class RawDate {
    final String ymd; final int y, m, d, start, end;
    RawDate(String ymd, int y, int m, int d, int start, int end){
      this.ymd = ymd; this.y = y; this.m = m; this.d = d; this.start = start; this.end = end;
    }
  }

  static List<RawDate> findDates(String s){
    List<RawDate> out = new ArrayList<>();
    if(s == null || s.isEmpty()) return out;
    collectDates(P_KOR, s, out);
    collectDates(P_SEP, s, out);
    out.sort(Comparator.comparingInt(a -> a.start));
    // 겹치는 구간 제거
    List<RawDate> clean = new ArrayList<>();
    int lastEnd = -1;
    for(RawDate r : out){
      if(r.start >= lastEnd){ clean.add(r); lastEnd = r.end; }
    }
    return clean;
  }

  static void collectDates(Pattern p, String s, List<RawDate> out){
    Matcher m = p.matcher(s);
    while(m.find()){
      int y = parseOcrInt(m.group(1));
      int mo = parseOcrInt(m.group(2));
      int da = parseOcrInt(m.group(3));
      if(y < 0 || mo < 0 || da < 0) continue;
      if(y >= 20 && y <= 99) y += 2000;
      if(!validDate(y, mo, da)) continue;
      String ymd = String.format(Locale.ROOT, "%04d-%02d-%02d", y, mo, da);
      out.add(new RawDate(ymd, y, mo, da, m.start(), m.end()));
    }
  }

  static int parseOcrInt(String raw){
    if(raw == null || raw.isEmpty()) return -1;
    StringBuilder b = new StringBuilder(raw.length());
    for(int i = 0; i < raw.length(); i++){
      char c = raw.charAt(i);
      if(c >= '0' && c <= '9') b.append(c);
      else if(c == 'O' || c == 'o') b.append('0');
      else if(c == 'I' || c == 'l' || c == '|') b.append('1');
      else return -1;
    }
    try{ return Integer.parseInt(b.toString()); }catch(Exception e){ return -1; }
  }

  public static boolean validDate(int y, int m, int d){
    if(y < 2020 || y > 2099 || m < 1 || m > 12 || d < 1) return false;
    int max = maxDay(y, m);
    return d <= max;
  }

  static int maxDay(int y, int m){
    switch(m){
      case 2: return ((y % 4 == 0 && y % 100 != 0) || y % 400 == 0) ? 29 : 28;
      case 4: case 6: case 9: case 11: return 30;
      default: return 31;
    }
  }

  static String extractTitle(List<Line> sorted){
    Line best = null;
    int bestScore = Integer.MIN_VALUE;
    for(Line l : sorted){
      String t = l.text.replaceAll("\\s+", " ").trim();
      if(t.length() < 2 || t.length() > 60) continue;
      // 숫자·기호만 있는 줄(바코드·가격·날짜) 제외
      if(t.replaceAll("[0-9\\s.,\\-/:~∼〜()원₩]+", "").isEmpty()) continue;
      if(!findDates(t).isEmpty()) continue;
      if(TITLE_NOISE.matcher(t).matches()) continue;
      // 한글이나 영문이 최소 2글자 이상
      int letters = 0;
      for(int i = 0; i < t.length(); i++){
        char c = t.charAt(i);
        if((c >= 0xAC00 && c <= 0xD7A3) || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) letters++;
      }
      if(letters < 2) continue;

      int sc = l.height * 10;
      // 너무 긴 설명 문장보다 상품명 길이(4~30자) 선호
      if(t.length() >= 4 && t.length() <= 32) sc += 40;
      if(t.endsWith("요.") || t.endsWith("다.") || t.contains("불가") || t.contains("매장")) sc -= 200;
      if(best == null || sc > bestScore || (sc == bestScore && l.y < best.y)){
        best = l; bestScore = sc;
      }
    }
    if(best == null) return "";
    String out = best.text.replaceAll("\\s+", " ").trim();
    return out.length() > 50 ? out.substring(0, 50).trim() : out;
  }

  /** 로컬 날짜 기준으로 오늘부터 만료일까지 남은 일수. 0=오늘 만료, 음수=지남, null=날짜 없음 */
  public static Integer daysLeft(String ymd, long nowMs){
    if(ymd == null || ymd.length() != 10) return null;
    try{
      int y = Integer.parseInt(ymd.substring(0, 4));
      int m = Integer.parseInt(ymd.substring(5, 7));
      int d = Integer.parseInt(ymd.substring(8, 10));
      if(!validDate(y, m, d)) return null;
      Calendar now = Calendar.getInstance();
      now.setTimeInMillis(nowMs);
      Calendar today = Calendar.getInstance();
      today.clear();
      today.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
      Calendar exp = Calendar.getInstance();
      exp.clear();
      exp.set(y, m - 1, d);
      long diff = exp.getTimeInMillis() - today.getTimeInMillis();
      return (int) Math.round(diff / 86400000.0);
    }catch(Exception e){ return null; }
  }

  public static String ddayLabel(Integer days){
    if(days == null) return "기한 없음";
    if(days < 0) return "만료됨";
    if(days == 0) return "오늘 만료";
    return "D-" + days;
  }

  public static String formatDisplayDate(String ymd){
    if(ymd == null || ymd.length() != 10) return "날짜 없음";
    return ymd.replace('-', '.');
  }
}
