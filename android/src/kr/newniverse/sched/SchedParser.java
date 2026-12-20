package kr.newniverse.sched;

import java.util.*;
import java.util.regex.*;

/**
 * v63 종이 안내문·청첩장·알림장 OCR 및 모바일 청첩장 HTML/SMS 파서.
 * 안드로이드 의존성 없이 순수 Java로 작성해 단위 시험 가능.
 * 연도 없는 M월 D일은 45일 초과 과거일 때만 내년으로 넘김.
 */
public final class SchedParser {
  private SchedParser(){}

  public static final long DAY_MS = 86400_000L;
  static final TimeZone KST = TimeZone.getTimeZone("Asia/Seoul");

  public static final class Draft {
    public String title = "";
    public int year = 0;      // 0이면 날짜 못 찾음
    public int month = 0;     // 1..12
    public int day = 0;       // 1..31
    public int hour = -1;     // 0..23, -1이면 시간 없음(종일)
    public int minute = 0;    // 0..59
    public boolean hasTime = false;
    public String location = "";
    public String sourceType = "photo"; // photo | link | sms
    public String sourceUrl = "";
    public String rawSnippet = "";
    public boolean jsOnlyFallback = false;

    public boolean hasDate(){ return year >= 2000 && month >= 1 && month <= 12 && day >= 1 && day <= 31; }
    public String ymd(){ return hasDate() ? String.format(Locale.US, "%04d-%02d-%02d", year, month, day) : ""; }
    public String hm(){ return hasTime && hour >= 0 ? String.format(Locale.US, "%02d:%02d", hour, minute) : ""; }
  }

  static final class DateCand {
    int y, m, d, hour = -1, min = 0;
    boolean hasTime = false;
    int score = 0;
    int pos = 0;
  }

  private static final Pattern P_YMD_KO = Pattern.compile(
      "(?<!\\d)(\\d{4}|'?\\d{2})\\s*년\\s*(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일?");
  private static final Pattern P_YMD_SEP = Pattern.compile(
      "(?<!\\d)(\\d{4})\\s*[.\\-/]\\s*(\\d{1,2})\\s*[.\\-/]\\s*(\\d{1,2})(?!\\d)");
  private static final Pattern P_MD_KO = Pattern.compile(
      "(?<!\\d)(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
  private static final Pattern P_MD_SEP = Pattern.compile(
      "(?<!\\d)(\\d{1,2})\\s*[./]\\s*(\\d{1,2})(?:\\s*[\\(\\[]\\s*[월화수목금토일]\\s*[\\)\\]])(?!\\d)");
  private static final Pattern P_ISO_DT = Pattern.compile(
      "(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2}))?");

  private static final Pattern P_TIME_KO = Pattern.compile(
      "(?:(오전|오후|낮|저녁|밤|정오|AM|PM|am|pm)\\s*)?(\\d{1,2})\\s*시(?:\\s*(\\d{1,2})\\s*분|\\s*(반))?");
  private static final Pattern P_TIME_COLON = Pattern.compile(
      "(?:(오전|오후|낮|저녁|밤|AM|PM|am|pm)\\s*)?(?<!\\d)(\\d{1,2})\\s*:\\s*(\\d{2})(?!\\d)");

  private static final Pattern P_EVENT_KW = Pattern.compile(
      "일시|예식|결혼식|결혼|날짜|행사|일정|개최|출발|등교|참관|발표회|운동회|졸업식|입학식|돌잔치|개업식|초대|모임|수업|체험|소풍|공연|전시|예약|시상식|설명회");
  private static final Pattern P_DEADLINE_KW = Pattern.compile(
      "마감|접수|제출|회신|신청\\s*기한|신청\\s*마감|발송일|작성일|출력일|인쇄|까지\\s*제출|까지\\s*신청");

  private static final Pattern P_WEDDING_KW = Pattern.compile(
      "청첩장|결혼합니다|결혼식|예식장|예식\\s*안내|신랑|신부|혼주|백년가약|웨딩홀|화촉|모시는\\s*글");
  private static final Pattern P_SCHOOL_KW = Pattern.compile(
      "가정통신문|알림장|현장체험학습|학부모|공개수업|운동회|발표회|방학식|졸업식|입학식|소풍|준비물|학교|유치원|어린이집|초등학교|중학교|고등학교");

  private static final Pattern P_GROOM = Pattern.compile("신랑\\s*[:·\\s]?\\s*([가-힣]{2,4})");
  private static final Pattern P_BRIDE = Pattern.compile("신부\\s*[:·\\s]?\\s*([가-힣]{2,4})");
  private static final Pattern P_COUPLE_PAIR = Pattern.compile(
      "([가-힣]{2,4})\\s*(?:♥|♡|&|·|ㆍ|\\+|그리고)\\s*([가-힣]{2,4})(?:\\s*(?:결혼|예식|웨딩|청첩))?");

  private static final Pattern P_LOC_LABEL = Pattern.compile(
      "(?:장소|예식장|위치|오시는\\s*길|행사장)\\s*[:：\\-]?\\s*([^\\n\\r]{2,60})");
  private static final Pattern P_VENUE_LINE = Pattern.compile(
      "([^\\n\\r]{0,30}(?:웨딩홀|웨딩컨벤션|컨벤션|예식장|호텔|채플|아트홀|볼룸|그랜드홀|가든홀|강당|체육관|운동장|문화예술의전당|시민회관|복지관|도서관|박물관|미술관|센터)[^\\n\\r]{0,25})");
  private static final Pattern P_ADDR_LINE = Pattern.compile(
      "((?:서울|부산|대구|인천|광주|대전|울산|세종|경기|강원|충북|충남|전북|전남|경북|경남|제주|경상북도|경상남도|경기도|전라북도|전라남도|충청북도|충청남도)[가-힣\\s]{1,12}(?:시|군|구)\\s+[가-힣0-9\\-\\s]{3,35})");

  private static final Pattern P_URL = Pattern.compile("https?://[^\\s<>\"'\\)\\]】]+", Pattern.CASE_INSENSITIVE);
  private static final Pattern P_INVITE_HOST = Pattern.compile(
      "barunsoncard|mcard|bhandscard|premierpaper|thecard|itscard|bomtvcard|dearcard|feelmotioncard|card1st|salonde|fromtoday|dalpeng|wedding|marry|invit|chongcheop|chungcheop|m\\.card",
      Pattern.CASE_INSENSITIVE);
  private static final Pattern P_INVITE_SMS_KW = Pattern.compile(
      "청첩장|결혼식|결혼합니다|예식|초대장|돌잔치|모시는\\s*글|백년가약|모바일\\s*초대|개업식|전시회\\s*초대|행사\\s*안내|초대합니다");
  private static final Pattern P_SHORTENER = Pattern.compile(
      "(?:bit\\.ly|me2\\.do|url\\.kr|vo\\.la|han\\.gl|t\\.ly|goo\\.gl|tinyurl\\.com|is\\.gd|buly\\.kr|c11\\.kr|zrr\\.kr|ow\\.ly|rb\\.gy|cutt\\.ly|shorturl\\.at)(?:/|$)",
      Pattern.CASE_INSENSITIVE);
  private static final Pattern P_AD = Pattern.compile(
      "[\\(\\[【]\\s*광고\\s*[\\)\\]】]|광고\\)|무료\\s*수신\\s*거부|수신\\s*거부|080[\\s\\-]?\\d{3,4}[\\s\\-]?\\d{4}");
  private static final Pattern P_SUS = Pattern.compile(
      "https?://\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|\\.apk\\b|앱\\s*설치|원격\\s*제어|미납|과태료|체납|명의\\s*도용|검찰|수사",
      Pattern.CASE_INSENSITIVE);

  public static String extractInviteUrl(String smsText){
    if(smsText == null || smsText.trim().isEmpty()) return "";
    if(P_AD.matcher(smsText).find() || P_SUS.matcher(smsText).find()) return "";
    boolean hasKw = P_INVITE_SMS_KW.matcher(smsText).find();
    Matcher m = P_URL.matcher(smsText);
    while(m.find()){
      String u = cleanUrl(m.group());
      if(u.isEmpty()) continue;
      if(P_SHORTENER.matcher(u).find()) continue;
      if(u.toLowerCase(Locale.US).endsWith(".apk")) continue;
      if(P_INVITE_HOST.matcher(u).find() || hasKw) return u;
    }
    return "";
  }

  public static String extractFirstUrl(String text){
    if(text == null) return "";
    Matcher m = P_URL.matcher(text);
    if(m.find()) return cleanUrl(m.group());
    return "";
  }

  private static String cleanUrl(String u){
    if(u == null) return "";
    u = u.trim();
    while(u.endsWith(".") || u.endsWith(",") || u.endsWith(")") || u.endsWith("]") || u.endsWith("\"") || u.endsWith("'")){
      u = u.substring(0, u.length() - 1);
    }
    return u;
  }

  public static Draft parseText(String text, long nowMs, String sourceType){
    Draft d = new Draft();
    d.sourceType = sourceType == null ? "photo" : sourceType;
    if(text == null || text.trim().isEmpty()) return d;
    String clean = normalizeText(text);
    d.rawSnippet = clean.length() > 300 ? clean.substring(0, 300) : clean;

    DateCand best = pickBestDate(clean, nowMs);
    if(best != null){
      d.year = best.y;
      d.month = best.m;
      d.day = best.d;
      d.hasTime = best.hasTime;
      d.hour = best.hour;
      d.minute = best.min;
    }
    d.location = extractLocation(clean);
    d.title = extractTitle(clean);
    return d;
  }

  public static Draft parseHtml(String html, String url, long nowMs){
    Draft d = new Draft();
    d.sourceType = "link";
    d.sourceUrl = url == null ? "" : url;
    if(html == null || html.trim().isEmpty()){
      d.jsOnlyFallback = true;
      return d;
    }

    String titleTag = decodeHtml(firstGroup(html, "<title[^>]*>([\\s\\S]*?)</title>"));
    String ogTitle = decodeHtml(extractMeta(html, "og:title"));
    String ogDesc = decodeHtml(extractMeta(html, "og:description"));
    String metaDesc = decodeHtml(extractMeta(html, "description"));

    String ldTitle = "", ldDate = "", ldLoc = "";
    Matcher ldM = Pattern.compile("<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>([\\s\\S]*?)</script>", Pattern.CASE_INSENSITIVE).matcher(html);
    while(ldM.find()){
      String blk = ldM.group(1);
      if(blk == null) continue;
      if(ldDate.isEmpty()) ldDate = firstGroup(blk, "\"startDate\"\\s*:\\s*\"([^\"]+)\"");
      if(ldTitle.isEmpty()) ldTitle = firstGroup(blk, "\"name\"\\s*:\\s*\"([^\"]+)\"");
      if(ldLoc.isEmpty()){
        String locBlock = firstGroup(blk, "\"location\"\\s*:\\s*\\{([\\s\\S]*?)\\}");
        if(!locBlock.isEmpty()) ldLoc = firstGroup(locBlock, "\"name\"\\s*:\\s*\"([^\"]+)\"");
      }
    }

    String body = html
        .replaceAll("(?is)<script[^>]*>[\\s\\S]*?</script>", " ")
        .replaceAll("(?is)<style[^>]*>[\\s\\S]*?</style>", " ")
        .replaceAll("(?is)<noscript[^>]*>[\\s\\S]*?</noscript>", " ")
        .replaceAll("(?i)<(?:br|p|div|li|tr|h[1-6])[^>]*>", "\n")
        .replaceAll("<[^>]+>", " ");
    body = normalizeText(decodeHtml(body));

    StringBuilder combined = new StringBuilder();
    if(!ogTitle.isEmpty()) combined.append(ogTitle).append("\n");
    if(!titleTag.isEmpty() && !titleTag.equals(ogTitle)) combined.append(titleTag).append("\n");
    if(!ogDesc.isEmpty()) combined.append(ogDesc).append("\n");
    if(!metaDesc.isEmpty() && !metaDesc.equals(ogDesc)) combined.append(metaDesc).append("\n");
    if(!ldTitle.isEmpty()) combined.append(ldTitle).append("\n");
    if(!ldDate.isEmpty()) combined.append("일시: ").append(ldDate).append("\n");
    if(!ldLoc.isEmpty()) combined.append("장소: ").append(ldLoc).append("\n");
    combined.append(body);

    Draft parsed = parseText(combined.toString(), nowMs, "link");
    parsed.sourceUrl = d.sourceUrl;

    if(!parsed.hasDate() && !ldDate.isEmpty()){
      Matcher im = P_ISO_DT.matcher(ldDate);
      if(im.find()){
        int y = parseInt(im.group(1), 0), mo = parseInt(im.group(2), 0), dy = parseInt(im.group(3), 0);
        if(validYmd(y, mo, dy)){
          parsed.year = y; parsed.month = mo; parsed.day = dy;
          if(im.group(4) != null){
            parsed.hasTime = true;
            parsed.hour = parseInt(im.group(4), 0);
            parsed.minute = parseInt(im.group(5), 0);
          }
        }
      }
    }

    if(parsed.title.isEmpty() || parsed.title.equals("일정") || parsed.title.equals("결혼식")){
      String tBest = !ogTitle.isEmpty() ? ogTitle : (!ldTitle.isEmpty() ? ldTitle : titleTag);
      tBest = cleanTitle(tBest);
      if(!tBest.isEmpty()){
        parsed.title = tBest.length() > 36 ? tBest.substring(0, 36) : tBest;
      }
    }
    if(parsed.location.isEmpty() && !ldLoc.isEmpty()){
      parsed.location = cleanLine(ldLoc);
    }

    if(!parsed.hasDate()){
      boolean spaShell = body.length() < 120
          || html.contains("id=\"root\"") || html.contains("id=\"app\"")
          || html.contains("__NEXT_DATA__") || html.contains("__NUXT__");
      parsed.jsOnlyFallback = spaShell || body.length() < 200;
    }
    return parsed;
  }

  private static DateCand pickBestDate(String text, long nowMs){
    Calendar nowCal = Calendar.getInstance(KST);
    nowCal.setTimeInMillis(nowMs);
    int curY = nowCal.get(Calendar.YEAR);
    long nowDayMs = dayStartMs(curY, nowCal.get(Calendar.MONTH) + 1, nowCal.get(Calendar.DAY_OF_MONTH));

    List<DateCand> cands = new ArrayList<>();

    Matcher m1 = P_YMD_KO.matcher(text);
    while(m1.find()){
      String ys = m1.group(1).replace("'", "");
      int y = parseInt(ys, 0);
      if(y < 100) y += 2000;
      int mo = parseInt(m1.group(2), 0), dy = parseInt(m1.group(3), 0);
      if(validYmd(y, mo, dy)) cands.add(makeCand(text, m1.start(), m1.end(), y, mo, dy, 20));
    }

    Matcher m2 = P_YMD_SEP.matcher(text);
    while(m2.find()){
      int y = parseInt(m2.group(1), 0), mo = parseInt(m2.group(2), 0), dy = parseInt(m2.group(3), 0);
      if(validYmd(y, mo, dy) && !nearPos(cands, m2.start()))
        cands.add(makeCand(text, m2.start(), m2.end(), y, mo, dy, 18));
    }

    Matcher m3 = P_MD_KO.matcher(text);
    while(m3.find()){
      if(nearPos(cands, m3.start())) continue;
      int mo = parseInt(m3.group(1), 0), dy = parseInt(m3.group(2), 0);
      if(!validYmd(curY, mo, dy)) continue;
      int y = resolveNoYear(curY, mo, dy, nowDayMs);
      cands.add(makeCand(text, m3.start(), m3.end(), y, mo, dy, 12));
    }

    Matcher m4 = P_MD_SEP.matcher(text);
    while(m4.find()){
      if(nearPos(cands, m4.start())) continue;
      int mo = parseInt(m4.group(1), 0), dy = parseInt(m4.group(2), 0);
      if(!validYmd(curY, mo, dy)) continue;
      int y = resolveNoYear(curY, mo, dy, nowDayMs);
      cands.add(makeCand(text, m4.start(), m4.end(), y, mo, dy, 10));
    }

    if(cands.isEmpty()) return null;
    Collections.sort(cands, (a, b) -> {
      if(b.score != a.score) return b.score - a.score;
      return a.pos - b.pos;
    });
    return cands.get(0);
  }

  private static int resolveNoYear(int curY, int mo, int dy, long nowDayMs){
    long candMs = dayStartMs(curY, mo, dy);
    long diffDays = (candMs - nowDayMs) / DAY_MS;
    if(diffDays < -45) return curY + 1;
    return curY;
  }

  private static boolean nearPos(List<DateCand> list, int pos){
    for(DateCand c : list) if(Math.abs(c.pos - pos) <= 8) return true;
    return false;
  }

  private static DateCand makeCand(String text, int start, int end, int y, int mo, int dy, int baseScore){
    DateCand c = new DateCand();
    c.y = y; c.m = mo; c.d = dy; c.pos = start; c.score = baseScore;

    int lineStart = text.lastIndexOf('\n', Math.max(0, start - 1));
    lineStart = lineStart < 0 ? 0 : lineStart + 1;
    int lineEnd = text.indexOf('\n', end);
    if(lineEnd < 0) lineEnd = text.length();

    String before = text.substring(Math.max(lineStart, start - 32), start);
    String after = text.substring(end, Math.min(lineEnd, end + 42));
    String around = before + " " + after;

    if(P_EVENT_KW.matcher(around).find()) c.score += 40;
    if(P_DEADLINE_KW.matcher(before).find() || P_DEADLINE_KW.matcher(after.substring(0, Math.min(14, after.length()))).find()){
      c.score -= 55;
    }

    parseTimeIn(after, c);
    if(c.hasTime) c.score += 15;
    return c;
  }

  private static void parseTimeIn(String s, DateCand c){
    if(s == null || s.isEmpty()) return;
    int nl = s.indexOf('\n');
    if(nl >= 0){
      int nl2 = s.indexOf('\n', nl + 1);
      if(nl2 > 0) s = s.substring(0, nl2);
    }
    Matcher m1 = P_TIME_KO.matcher(s);
    if(m1.find()){
      String ap = m1.group(1);
      int h = parseInt(m1.group(2), -1);
      int mi = m1.group(4) != null ? 30 : parseInt(m1.group(3), 0);
      if(h >= 0 && h <= 23 && mi >= 0 && mi <= 59){
        c.hour = applyAmPm(h, ap);
        c.min = mi;
        c.hasTime = true;
        return;
      }
    }
    Matcher m2 = P_TIME_COLON.matcher(s);
    if(m2.find()){
      String ap = m2.group(1);
      int h = parseInt(m2.group(2), -1);
      int mi = parseInt(m2.group(3), 0);
      if(h >= 0 && h <= 23 && mi >= 0 && mi <= 59){
        c.hour = applyAmPm(h, ap);
        c.min = mi;
        c.hasTime = true;
      }
    }
  }

  private static int applyAmPm(int h, String ap){
    if(ap == null) return h;
    String a = ap.trim().toLowerCase(Locale.US);
    if(a.equals("정오")) return 12;
    if(a.equals("오후") || a.equals("저녁") || a.equals("밤") || a.equals("pm")){
      if(h >= 1 && h <= 11) return h + 12;
    } else if(a.equals("낮")){
      if(h >= 1 && h <= 6) return h + 12;
    } else if(a.equals("오전") || a.equals("am")){
      if(h == 12) return 0;
    }
    return h;
  }

  private static String extractLocation(String text){
    Matcher m1 = P_LOC_LABEL.matcher(text);
    if(m1.find()){
      String loc = cleanLine(m1.group(1));
      if(loc.length() >= 2) return loc;
    }
    Matcher m2 = P_VENUE_LINE.matcher(text);
    if(m2.find()){
      String loc = cleanLine(m2.group(1));
      if(loc.length() >= 2) return loc;
    }
    Matcher m3 = P_ADDR_LINE.matcher(text);
    if(m3.find()){
      String loc = cleanLine(m3.group(1));
      if(loc.length() >= 4) return loc;
    }
    return "";
  }

  private static String extractTitle(String text){
    if(P_WEDDING_KW.matcher(text).find()){
      String g = firstGroupPattern(text, P_GROOM);
      String b = firstGroupPattern(text, P_BRIDE);
      if(!g.isEmpty() && !b.isEmpty()) return g + "·" + b + " 결혼식";
      Matcher cp = P_COUPLE_PAIR.matcher(text);
      if(cp.find()){
        String n1 = cp.group(1), n2 = cp.group(2);
        if(!isStopName(n1) && !isStopName(n2)) return n1 + "·" + n2 + " 결혼식";
      }
      return "결혼식";
    }
    String[] lines = text.split("\n");
    if(P_SCHOOL_KW.matcher(text).find()){
      for(String raw : lines){
        String ln = cleanTitle(raw);
        if(ln.length() < 3) continue;
        if(ln.equals("가정통신문") || ln.equals("알림장") || ln.equals("안내문")) continue;
        if(ln.matches("^[0-9.\\-/\\s년월일시분()]+$")) continue;
        return ln.length() > 32 ? ln.substring(0, 32) : ln;
      }
      return "학교 안내 일정";
    }
    for(String raw : lines){
      String ln = cleanTitle(raw);
      if(ln.length() < 3) continue;
      if(ln.matches("^[0-9.\\-/\\s년월일시분()]+$")) continue;
      if(ln.startsWith("일시") || ln.startsWith("장소") || ln.startsWith("문의")) continue;
      return ln.length() > 32 ? ln.substring(0, 32) : ln;
    }
    return "일정";
  }

  private static boolean isStopName(String s){
    return s == null || s.matches("신랑|신부|예식|결혼|오전|오후|토요일|일요일|장소|일시|초대|안내|모바일|청첩장");
  }

  private static String firstGroupPattern(String text, Pattern p){
    Matcher m = p.matcher(text);
    return m.find() && m.group(1) != null ? m.group(1).trim() : "";
  }

  private static String firstGroup(String text, String regex){
    Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text);
    return m.find() && m.group(1) != null ? m.group(1).trim() : "";
  }

  private static String extractMeta(String html, String key){
    Pattern p1 = Pattern.compile("<meta[^>]+(?:property|name)\\s*=\\s*[\"']" + Pattern.quote(key) + "[\"'][^>]+content\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE);
    Matcher m1 = p1.matcher(html);
    if(m1.find()) return m1.group(1).trim();
    Pattern p2 = Pattern.compile("<meta[^>]+content\\s*=\\s*[\"']([^\"']*)[\"'][^>]+(?:property|name)\\s*=\\s*[\"']" + Pattern.quote(key) + "[\"']", Pattern.CASE_INSENSITIVE);
    Matcher m2 = p2.matcher(html);
    if(m2.find()) return m2.group(1).trim();
    return "";
  }

  private static String decodeHtml(String s){
    if(s == null) return "";
    return s.replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&#x27;", "'");
  }

  private static String normalizeText(String s){
    if(s == null) return "";
    return s.replace("\r\n", "\n").replace("\r", "\n")
        .replaceAll("[ \t\u00A0]+", " ")
        .replaceAll("\n{3,}", "\n\n")
        .trim();
  }

  private static String cleanTitle(String s){
    if(s == null) return "";
    s = s.replaceAll("[\uD83C-\uDBFF\uDC00-\uDFFF★☆♥♡※■□▶▷◆◇●○]", " ");
    s = s.replaceAll("^\\s*[\\[【\\(][^\\]】\\)]{1,12}[\\]】\\)]\\s*", "");
    return s.replaceAll("\\s+", " ").trim();
  }

  private static String cleanLine(String s){
    if(s == null) return "";
    s = s.replaceAll("[\uD83C-\uDBFF\uDC00-\uDFFF★☆♥♡※]", " ");
    s = s.replaceAll("\\s+", " ").trim();
    return s.length() > 60 ? s.substring(0, 60).trim() : s;
  }

  private static boolean validYmd(int y, int m, int d){
    if(y < 2020 || y > 2099 || m < 1 || m > 12 || d < 1 || d > 31) return false;
    Calendar c = Calendar.getInstance(KST);
    c.setLenient(false);
    c.clear();
    c.set(y, m - 1, d);
    try { c.getTimeInMillis(); return true; } catch(Exception e){ return false; }
  }

  private static long dayStartMs(int y, int m, int d){
    Calendar c = Calendar.getInstance(KST);
    c.clear();
    c.set(y, m - 1, d, 0, 0, 0);
    return c.getTimeInMillis();
  }

  private static int parseInt(String s, int def){
    if(s == null) return def;
    try { return Integer.parseInt(s.trim()); } catch(Exception e){ return def; }
  }
}
