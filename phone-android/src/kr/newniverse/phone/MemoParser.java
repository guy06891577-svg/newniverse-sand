package kr.newniverse.phone;

import org.json.JSONObject;
import java.util.*;
import java.util.regex.*;

/**
 * v12 통화 복창 문장 자동 분류 파서 (순수 자바):
 * 통화 직후 말하거나 쓴 한 줄에서 「시간/날짜 · 장소 · 입금/금액」을 추출해요.
 * 과도한 오탐을 피하고, 확실히 잡힌 항목만 돌려줍니다.
 */
final class MemoParser {
  private MemoParser(){}

  static final class Parsed {
    boolean hasTime;
    boolean allDay;
    long whenMs;
    String timeLabel = "";
    String place = "";
    String money = "";
    long moneyWon;
    String moneyKind = "";

    boolean any(){ return hasTime || !place.isEmpty() || !money.isEmpty(); }

    JSONObject toJson(){
      JSONObject o = new JSONObject();
      try {
        o.put("hasTime", hasTime);
        o.put("allDay", allDay);
        o.put("whenMs", whenMs);
        o.put("timeLabel", timeLabel);
        o.put("place", place);
        o.put("money", money);
        o.put("moneyWon", moneyWon);
        o.put("moneyKind", moneyKind);
        o.put("any", any());
      } catch(Exception e){}
      return o;
    }
  }

  private static final String[] DOW_KO = {"","일요일","월요일","화요일","수요일","목요일","금요일","토요일"};

  // 과거 시제 가드 (어제/그제/작년/지난주에 있었던 일은 미래 일정으로 잡지 않음)
  private static final Pattern P_PAST_CTX = Pattern.compile("(?:^|\\s)(어제|그제|그저께|작년|지난\\s*주|지난\\s*달|지지난\\s*주)");

  // 상대 시각 (N분/시간/일 뒤·후)
  private static final Pattern P_REL_AFTER = Pattern.compile("(\\d{1,2})\\s*(분|시간|일)\\s*(뒤|후)");

  // 명시적 날짜: YYYY.M.D / YYYY-M-D / YYYY/M/D
  private static final Pattern P_ISO_DATE = Pattern.compile("(?<![\\d.])(20\\d{2}|\\d{2})[.\\-/](\\d{1,2})[.\\-/](\\d{1,2})(?![\\d.])");
  // 한국어 날짜: (내년|올해|2027년|27년)? M월 D일
  private static final Pattern P_KO_DATE = Pattern.compile("(?:(내년|다음\\s*해|내후년|올해|20\\d{2}\\s*년|'\\d{2}\\s*년|\\d{2}\\s*년)\\s*)?(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
  // 짧은 M/D 날짜 (공백·문장 경계)
  private static final Pattern P_SLASH_DATE = Pattern.compile("(?<![\\d./\\-])(\\d{1,2})/(\\d{1,2})(?![\\d./\\-])");
  // 상대 날짜
  private static final Pattern P_REL_DAY = Pattern.compile("(오늘|내일|모레|글피)");
  // 요일: (이번주|다음주|다다음주)? X요일
  private static final Pattern P_DOW = Pattern.compile("(?:(이번\\s*주|다음\\s*주|다다음\\s*주)\\s*)?([월화수목금토일])요일");

  // 시각: (오전|오후|아침|낮|저녁|밤|새벽)? (숫자시 [숫자분|반] | 한글시 [숫자분|반] | HH:MM) | 정오 | 자정
  private static final Pattern P_NOON = Pattern.compile("(정오|자정)");
  private static final Pattern P_TIME_COLON = Pattern.compile("(?:(오전|오후|아침|낮|저녁|밤|새벽)\\s*)?(?<![\\d:\\-])(\\d{1,2}):(\\d{2})(?![\\d:\\-])");
  private static final Pattern P_TIME_KO_NUM = Pattern.compile("(?:(오전|오후|아침|낮|저녁|밤|새벽)\\s*)?(?<!\\d)(\\d{1,2})\\s*시(?!간)(?:\\s*(?:(\\d{1,2})\\s*분|(반)))?");
  private static final Pattern P_TIME_KO_WORD = Pattern.compile("(?:(오전|오후|아침|낮|저녁|밤|새벽)\\s*)?(열두|열한|열|아홉|여덟|일곱|여섯|다섯|네|세|두|한)\\s*시(?!간)(?:\\s*(?:(\\d{1,2})\\s*분|(반)))?");

  // 금액: (앞쪽 종류)? + 금액 본체 + (뒤쪽 종류)?
  private static final String MONEY_KIND_CORE = "입금|송금|이체|결제|견적|잔금|계약금|수금|환불|정산";
  private static final String MONEY_KIND_PAT = "(" + MONEY_KIND_CORE + ")";
  // 복합 한국어 금액: 예) 1억 2천만원, 5만 원, 3만 5천원, 20만원, 5천원, 150,000원, 5만 입금
  private static final Pattern P_MONEY_KO = Pattern.compile(
      "(?:" + MONEY_KIND_PAT + "\\s*)?" +
      "((?:[\\d,]+\\s*억\\s*)?(?:(?:\\d+\\s*천\\s*)?(?:\\d+\\s*백\\s*)?\\d*\\s*만\\s*)?(?:\\d+\\s*천\\s*)?(?:\\d+\\s*백\\s*)?(?:\\d{1,3}(?:,\\d{3})+\\s*|\\d{1,9}\\s*)?원" +
      "|(?:\\d{1,4}\\s*억\\s*)?(?:(?:\\d+\\s*천\\s*)?\\d*\\s*만(?:\\s*\\d{1,4}\\s*천)?|\\d{1,4}\\s*천)(?=\\s*(?:" + MONEY_KIND_CORE + ")))" +
      "(?:\\s*" + MONEY_KIND_PAT + ")?");

  // 전화번호 마스킹 (오탐 방지)
  private static final Pattern P_PHONE = Pattern.compile("(?<!\\d)(?:\\+?82[\\s\\-]?|0\\d{1,2}[\\s\\-]?)\\d{3,4}[\\s\\-]\\d{4}(?!\\d)");

  // 장소: 확실한 장소 접미사/명사 + 선택적 위치어
  private static final String PLACE_SUFFIX =
      "(?:역|터미널|공항|정류장|주차장|휴게소|사거리|오거리|로터리|삼거리|교차로|대교|공원|시장|광장" +
      "|병원|의원|치과|한의원|약국|보건소|시청|구청|군청|도청|면사무소|읍사무소|동사무소|주민센터|행정복지센터" +
      "|세무서|경찰서|우체국|은행|법원|초등학교|중학교|고등학교|대학교|학교|유치원|어린이집|학원|도서관|박물관|미술관|체육관|복지관|회관|센터|공단|공사|협회" +
      "|사무실|회사|공장|창고|매장|가게|점포|지점|본점|본사|지사|거래처|현장|작업실|스튜디오" +
      "|카페|식당|음식점|호텔|모텔|펜션|한옥|마트|백화점|편의점|주유소|정비소|카센터|미용실|목욕탕|사우나|헬스장" +
      "|교회|성당|빌딩|타워|프라자|상가|아파트|오피스텔|하우스)";
  private static final String PLACE_POS = "(?:\\s+(?:\\d{1,2}번\\s*출구|\\d{1,2}층(?:\\s*로비)?|\\d{1,4}호|앞|뒤|옆|안|근처|입구|로비|지하))";

  private static final Pattern P_PLACE_SUFFIX = Pattern.compile(
      "([가-힣A-Za-z0-9]{0,12}" + PLACE_SUFFIX + ")" +
      "(" + PLACE_POS + ")?" +
      "(?:에서|으로|로|에|까지)?(?=$|\\s|[,·.])");

  private static final Pattern P_PLACE_EXIT = Pattern.compile(
      "([가-힣A-Za-z0-9]{1,12}역)\\s+(\\d{1,2}번\\s*출구)(?:\\s*(앞|옆|근처))?");

  // 조사 기반 장소: "~에서", "~앞에서", "~근처에서"
  private static final Pattern P_PLACE_LOC = Pattern.compile(
      "(?:^|\\s)([가-힣A-Za-z]{2,12}(?:\\s+(?:앞|근처|입구))?)(?:에서)(?=$|\\s|[,·.])");

  private static final Set<String> NON_PLACE_WORDS = new HashSet<>(Arrays.asList(
      "전화","문자","카톡","카카오톡","메일","이메일","계좌","현금","카드","통장","모바일","인터넷",
      "말","일","것","거","때","쪽","편","번","원","만","시","분","월","년",
      "내일","오늘","모레","글피","어제","그제","오전","오후","아침","점심","저녁","밤","새벽",
      "이번주","다음주","지난주","올해","내년","작년",
      "집사람","아내","남편","아들","딸","엄마","아빠","부모님","가족","친구","형","동생","누나","언니",
      "사장님","대표님","팀장님","과장님","부장님","대리님","실장님","교수님","선생님","기사님","고객님","손님","담당자",
      "주문","배송","배달","택배","견적","결제","입금","송금","이체","수금","환불","정산","계약","계약금","잔금",
      "미팅","회의","약속","교육","수업","강의","연수","출장","행사","방문","연락","확인","준비","진행","작업","요청","문의",
      "다시","먼저","바로","나중에","빨리","천천히","조금","많이","전부","모두","함께","같이","혼자","여기","거기","저기"
  ));

  private static final Set<String> MODIFIER_STOP = new HashSet<>(Arrays.asList(
      "내일","오늘","모레","글피","어제","오전","오후","아침","점심","저녁","밤","새벽",
      "이번","다음","지난","올해","내년","월","화","수","목","금","토","일",
      "입금","송금","이체","결제","견적","잔금","계약금","수금","주문","배송","연락","전화","문자","미팅","회의","약속","방문","가기","오기로","확인","다시","꼭","좀","약","총"
  ));

  static Parsed parse(String raw, long nowMs, TimeZone tz){
    Parsed out = new Parsed();
    if(raw == null) return out;
    String text = raw.replaceAll("\\s+", " ").trim();
    if(text.isEmpty()) return out;
    if(tz == null) tz = TimeZone.getDefault();

    boolean[] masked = new boolean[text.length()];
    // 전화번호는 먼저 마스킹
    markMatches(P_PHONE, text, masked);

    // 1) 금액/입금 먼저 추출 (숫자가 시간/장소로 오탐되는 것 방지)
    extractMoney(text, masked, out);

    // 2) 날짜/시간 추출
    extractDateTime(text, nowMs, tz, masked, out);

    // 3) 장소 추출 (날짜/시간·금액 마스킹된 영역 제외)
    extractPlace(text, masked, out);

    return out;
  }

  private static void markMatches(Pattern p, String s, boolean[] masked){
    Matcher m = p.matcher(s);
    while(m.find()) mark(masked, m.start(), m.end());
  }

  private static void mark(boolean[] masked, int start, int end){
    for(int i = Math.max(0, start); i < Math.min(masked.length, end); i++) masked[i] = true;
  }

  private static boolean isMasked(boolean[] masked, int start, int end){
    for(int i = Math.max(0, start); i < Math.min(masked.length, end); i++){
      if(masked[i]) return true;
    }
    return false;
  }

  // ================= 금액/입금 =================
  private static void extractMoney(String text, boolean[] masked, Parsed out){
    Matcher m = P_MONEY_KO.matcher(text);
    while(m.find()){
      if(isMasked(masked, m.start(), m.end())) continue;
      String kBefore = m.group(1);
      String body = m.group(2);
      String kAfter = m.group(3);
      if(body == null || body.trim().isEmpty()) continue;
      long won = parseWon(body);
      if(won <= 0 || won > 10_000_000_000L) continue;

      String kind = "";
      if(kAfter != null && !kAfter.isEmpty()) kind = kAfter;
      else if(kBefore != null && !kBefore.isEmpty()) kind = kBefore;

      out.moneyWon = won;
      out.moneyKind = kind;
      out.money = formatWon(won) + (kind.isEmpty() ? "" : " " + kind);
      mark(masked, m.start(), m.end());
      return;
    }
  }

  static long parseWon(String raw){
    if(raw == null) return 0;
    String s = raw.replace(",", "").replace("원", "").trim();
    if(s.isEmpty()) return 0;
    if(s.matches("\\d+")){
      try { return Long.parseLong(s); } catch(Exception e){ return 0; }
    }
    long total = 0;
    long sec = 0;
    Matcher m = Pattern.compile("(\\d*)\\s*(억|만|천|백)|(\\d+)").matcher(s);
    boolean any = false;
    while(m.find()){
      if(m.group().trim().isEmpty()) continue;
      any = true;
      if(m.group(2) != null){
        String ns = m.group(1);
        long n = (ns == null || ns.isEmpty()) ? 1 : Long.parseLong(ns);
        String u = m.group(2);
        if("억".equals(u)){
          long part = sec + (ns != null && !ns.isEmpty() ? n : (sec == 0 ? 1 : 0));
          total += part * 100_000_000L;
          sec = 0;
        } else if("만".equals(u)){
          long part = sec + (ns != null && !ns.isEmpty() ? n : (sec == 0 ? 1 : 0));
          total += part * 10_000L;
          sec = 0;
        } else if("천".equals(u)){
          sec += n * 1_000L;
        } else if("백".equals(u)){
          sec += n * 100L;
        }
      } else if(m.group(3) != null){
        sec += Long.parseLong(m.group(3));
      }
    }
    return any ? total + sec : 0;
  }

  static String formatWon(long won){
    if(won >= 100_000_000L && won % 10_000L == 0){
      long eok = won / 100_000_000L;
      long man = (won % 100_000_000L) / 10_000L;
      return man == 0 ? (eok + "억 원") : (eok + "억 " + man + "만 원");
    }
    if(won >= 10_000L && won % 10_000L == 0){
      return (won / 10_000L) + "만 원";
    }
    if(won >= 10_000L && won % 1_000L == 0){
      long man = won / 10_000L;
      long cheon = (won % 10_000L) / 1_000L;
      return man + "만 " + cheon + "천 원";
    }
    return String.format(Locale.US, "%,d원", won);
  }

  // ================= 날짜/시간 =================
  private static void extractDateTime(String text, long nowMs, TimeZone tz, boolean[] masked, Parsed out){
    Calendar now = Calendar.getInstance(tz);
    now.setTimeInMillis(nowMs);
    int nowY = now.get(Calendar.YEAR);
    int nowM = now.get(Calendar.MONTH) + 1;
    int nowD = now.get(Calendar.DAY_OF_MONTH);

    // 0) 상대 뒤/후 ("30분 뒤", "2시간 후", "3일 뒤")
    Matcher mRelAfter = P_REL_AFTER.matcher(text);
    if(mRelAfter.find() && !isMasked(masked, mRelAfter.start(), mRelAfter.end())){
      int n = Integer.parseInt(mRelAfter.group(1));
      String unit = mRelAfter.group(2);
      if(n > 0 && n <= 60){
        Calendar c = (Calendar) now.clone();
        if("분".equals(unit)){
          c.add(Calendar.MINUTE, n);
          c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
          out.hasTime = true; out.allDay = false; out.whenMs = c.getTimeInMillis();
          out.timeLabel = formatDateTimeLabel(now, c, false, null);
          mark(masked, mRelAfter.start(), mRelAfter.end());
          return;
        } else if("시간".equals(unit)){
          c.add(Calendar.HOUR_OF_DAY, n);
          c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
          out.hasTime = true; out.allDay = false; out.whenMs = c.getTimeInMillis();
          out.timeLabel = formatDateTimeLabel(now, c, false, null);
          mark(masked, mRelAfter.start(), mRelAfter.end());
          return;
        } else if("일".equals(unit)){
          c.add(Calendar.DAY_OF_MONTH, n);
          mark(masked, mRelAfter.start(), mRelAfter.end());
          TimeHit th = findTime(text, masked);
          finishDateTime(now, c.get(Calendar.YEAR), c.get(Calendar.MONTH)+1, c.get(Calendar.DAY_OF_MONTH), true, th, tz, out);
          return;
        }
      }
    }

    boolean hasPastCue = P_PAST_CTX.matcher(text).find();

    boolean hasDate = false;
    int y = nowY, mo = nowM, d = nowD;
    String dateHint = null;

    // 1) ISO/점 날짜 (2027.1.6 / 27-01-06)
    Matcher mIso = P_ISO_DATE.matcher(text);
    if(mIso.find() && !isMasked(masked, mIso.start(), mIso.end())){
      int yy = Integer.parseInt(mIso.group(1));
      if(yy < 100) yy += 2000;
      int mm = Integer.parseInt(mIso.group(2));
      int dd = Integer.parseInt(mIso.group(3));
      if(validDate(yy, mm, dd)){
        y = yy; mo = mm; d = dd; hasDate = true;
        mark(masked, mIso.start(), mIso.end());
      }
    }

    // 2) 한국어 M월 D일 (+ 선택적 연도)
    if(!hasDate){
      Matcher mKo = P_KO_DATE.matcher(text);
      if(mKo.find() && !isMasked(masked, mKo.start(), mKo.end())){
        String yTok = mKo.group(1);
        int mm = Integer.parseInt(mKo.group(2));
        int dd = Integer.parseInt(mKo.group(3));
        boolean explicitYear = yTok != null && !yTok.isEmpty();
        int yy = nowY;
        if(explicitYear){
          String yt = yTok.replaceAll("\\s+", "");
          if(yt.startsWith("내년") || yt.startsWith("다음해")) yy = nowY + 1;
          else if(yt.startsWith("내후년")) yy = nowY + 2;
          else if(yt.startsWith("올해")) yy = nowY;
          else {
            String digits = yt.replaceAll("[^0-9]", "");
            if(digits.length() == 2) yy = 2000 + Integer.parseInt(digits);
            else if(digits.length() == 4) yy = Integer.parseInt(digits);
          }
        }
        if(validDate(yy, mm, dd)){
          if(!explicitYear && !hasPastCue){
            int diff = daysBetween(nowY, nowM, nowD, yy, mm, dd, tz);
            if(diff < -45 && validDate(yy + 1, mm, dd)){
              yy = yy + 1;
            }
          }
          y = yy; mo = mm; d = dd; hasDate = true;
          mark(masked, mKo.start(), mKo.end());
        }
      }
    }

    // 3) 짧은 M/D
    if(!hasDate){
      Matcher mSl = P_SLASH_DATE.matcher(text);
      if(mSl.find() && !isMasked(masked, mSl.start(), mSl.end())){
        int mm = Integer.parseInt(mSl.group(1));
        int dd = Integer.parseInt(mSl.group(2));
        int yy = nowY;
        if(validDate(yy, mm, dd)){
          if(!hasPastCue){
            int diff = daysBetween(nowY, nowM, nowD, yy, mm, dd, tz);
            if(diff < -45 && validDate(yy + 1, mm, dd)) yy = yy + 1;
          }
          y = yy; mo = mm; d = dd; hasDate = true;
          mark(masked, mSl.start(), mSl.end());
        }
      }
    }

    // 4) 상대 날짜 (오늘/내일/모레/글피)
    if(!hasDate){
      Matcher mRel = P_REL_DAY.matcher(text);
      if(mRel.find() && !isMasked(masked, mRel.start(), mRel.end())){
        String w = mRel.group(1);
        int add = "오늘".equals(w) ? 0 : "내일".equals(w) ? 1 : "모레".equals(w) ? 2 : 3;
        Calendar c = (Calendar) now.clone();
        c.add(Calendar.DAY_OF_MONTH, add);
        y = c.get(Calendar.YEAR); mo = c.get(Calendar.MONTH) + 1; d = c.get(Calendar.DAY_OF_MONTH);
        hasDate = true;
        dateHint = w;
        mark(masked, mRel.start(), mRel.end());
      }
    }

    // 5) 요일 (이번 주/다음 주/다다음주 X요일, 또는 X요일)
    if(!hasDate){
      Matcher mDow = P_DOW.matcher(text);
      if(mDow.find() && !isMasked(masked, mDow.start(), mDow.end())){
        String wk = mDow.group(1);
        char ch = mDow.group(2).charAt(0);
        int targetDow = dowFromKo(ch);
        if(targetDow > 0){
          Calendar c = (Calendar) now.clone();
          int curDow = c.get(Calendar.DAY_OF_WEEK);
          int diff;
          if(wk != null && !wk.isEmpty()){
            String wkn = wk.replaceAll("\\s+", "");
            int curMon = (curDow == Calendar.SUNDAY) ? 6 : (curDow - Calendar.MONDAY);
            int tgtMon = (targetDow == Calendar.SUNDAY) ? 6 : (targetDow - Calendar.MONDAY);
            int weekShift = wkn.startsWith("이번") ? 0 : wkn.startsWith("다음") ? 1 : 2;
            diff = weekShift * 7 + (tgtMon - curMon);
          } else {
            diff = (targetDow - curDow + 7) % 7;
          }
          c.add(Calendar.DAY_OF_MONTH, diff);
          y = c.get(Calendar.YEAR); mo = c.get(Calendar.MONTH) + 1; d = c.get(Calendar.DAY_OF_MONTH);
          hasDate = true;
          dateHint = (wk == null || wk.isEmpty()) ? (ch + "요일") : (wk.replaceAll("\\s+", " ") + " " + ch + "요일");
          mark(masked, mDow.start(), mDow.end());
        }
      }
    }

    if(hasPastCue && !hasDate) return;

    // 6) 시각 추출
    TimeHit th = findTime(text, masked);
    if(!hasDate && th == null) return;

    if(hasDate && dateHint != null && dateHint.endsWith("요일") && !dateHint.contains("주") && th != null){
      Calendar cand = calAt(y, mo, d, th.hour, th.min, tz);
      if(cand.getTimeInMillis() < nowMs - 5 * 60_000L){
        cand.add(Calendar.DAY_OF_MONTH, 7);
        y = cand.get(Calendar.YEAR); mo = cand.get(Calendar.MONTH) + 1; d = cand.get(Calendar.DAY_OF_MONTH);
      }
    }

    finishDateTime(now, y, mo, d, hasDate, th, tz, out);
    if(out.hasTime && dateHint != null && !dateHint.contains("주")){
      Calendar target = Calendar.getInstance(tz);
      target.setTimeInMillis(out.whenMs);
      out.timeLabel = formatDateTimeLabel(now, target, out.allDay, dateHint);
    }
  }

  private static void finishDateTime(Calendar now, int y, int mo, int d, boolean hasDate, TimeHit th, TimeZone tz, Parsed out){
    Calendar c;
    if(th != null){
      c = calAt(y, mo, d, th.hour, th.min, tz);
      if(!hasDate && c.getTimeInMillis() < now.getTimeInMillis() - 5 * 60_000L){
        c.add(Calendar.DAY_OF_MONTH, 1);
      }
      out.hasTime = true;
      out.allDay = false;
      out.whenMs = c.getTimeInMillis();
      out.timeLabel = formatDateTimeLabel(now, c, false, null);
    } else {
      c = calAt(y, mo, d, 0, 0, tz);
      out.hasTime = true;
      out.allDay = true;
      out.whenMs = c.getTimeInMillis();
      out.timeLabel = formatDateTimeLabel(now, c, true, null);
    }
  }

  private static final class TimeHit { int hour, min; }

  private static TimeHit findTime(String text, boolean[] masked){
    Matcher mn = P_NOON.matcher(text);
    if(mn.find() && !isMasked(masked, mn.start(), mn.end())){
      TimeHit t = new TimeHit();
      t.hour = "정오".equals(mn.group(1)) ? 12 : 0;
      t.min = 0;
      mark(masked, mn.start(), mn.end());
      return t;
    }
    Matcher mc = P_TIME_COLON.matcher(text);
    if(mc.find() && !isMasked(masked, mc.start(), mc.end())){
      String mer = mc.group(1);
      int h = Integer.parseInt(mc.group(2));
      int mi = Integer.parseInt(mc.group(3));
      if(h >= 0 && h <= 23 && mi >= 0 && mi <= 59){
        h = applyMeridiem(h, mer);
        if(h >= 0 && h <= 23){
          TimeHit t = new TimeHit(); t.hour = h; t.min = mi;
          mark(masked, mc.start(), mc.end());
          return t;
        }
      }
    }
    Matcher mk = P_TIME_KO_NUM.matcher(text);
    if(mk.find() && !isMasked(masked, mk.start(), mk.end())){
      String mer = mk.group(1);
      int h = Integer.parseInt(mk.group(2));
      int mi = 0;
      if(mk.group(3) != null) mi = Integer.parseInt(mk.group(3));
      else if(mk.group(4) != null) mi = 30;
      if(h >= 0 && h <= 24 && mi >= 0 && mi <= 59){
        if(h == 24) h = 0;
        h = applyMeridiem(h, mer);
        if(h >= 0 && h <= 23){
          TimeHit t = new TimeHit(); t.hour = h; t.min = mi;
          mark(masked, mk.start(), mk.end());
          return t;
        }
      }
    }
    Matcher mw = P_TIME_KO_WORD.matcher(text);
    if(mw.find() && !isMasked(masked, mw.start(), mw.end())){
      String mer = mw.group(1);
      int h = koWordToHour(mw.group(2));
      int mi = 0;
      if(mw.group(3) != null) mi = Integer.parseInt(mw.group(3));
      else if(mw.group(4) != null) mi = 30;
      if(h >= 1 && h <= 12 && mi >= 0 && mi <= 59){
        h = applyMeridiem(h, mer);
        if(h >= 0 && h <= 23){
          TimeHit t = new TimeHit(); t.hour = h; t.min = mi;
          mark(masked, mw.start(), mw.end());
          return t;
        }
      }
    }
    return null;
  }

  private static int applyMeridiem(int h, String mer){
    if(mer == null || mer.isEmpty()){
      if(h >= 1 && h <= 6) return h + 12;
      return h;
    }
    if("오후".equals(mer) || "저녁".equals(mer) || "밤".equals(mer)){
      if(h >= 1 && h <= 11) return h + 12;
      if("밤".equals(mer) && h == 12) return 0;
      return h;
    }
    if("낮".equals(mer)){
      if(h >= 1 && h <= 5) return h + 12;
      return h;
    }
    if("오전".equals(mer) || "아침".equals(mer) || "새벽".equals(mer)){
      if(h == 12) return 0;
      return h;
    }
    return h;
  }

  private static int koWordToHour(String w){
    if("한".equals(w)) return 1;
    if("두".equals(w)) return 2;
    if("세".equals(w)) return 3;
    if("네".equals(w)) return 4;
    if("다섯".equals(w)) return 5;
    if("여섯".equals(w)) return 6;
    if("일곱".equals(w)) return 7;
    if("여덟".equals(w)) return 8;
    if("아홉".equals(w)) return 9;
    if("열".equals(w)) return 10;
    if("열한".equals(w)) return 11;
    if("열두".equals(w)) return 12;
    return -1;
  }

  private static int dowFromKo(char c){
    switch(c){
      case '일': return Calendar.SUNDAY;
      case '월': return Calendar.MONDAY;
      case '화': return Calendar.TUESDAY;
      case '수': return Calendar.WEDNESDAY;
      case '목': return Calendar.THURSDAY;
      case '금': return Calendar.FRIDAY;
      case '토': return Calendar.SATURDAY;
      default: return 0;
    }
  }

  private static boolean validDate(int y, int mo, int d){
    if(y < 2000 || y > 2100 || mo < 1 || mo > 12 || d < 1 || d > 31) return false;
    Calendar c = Calendar.getInstance();
    c.setLenient(false);
    c.clear();
    c.set(y, mo - 1, d);
    try { c.getTimeInMillis(); return true; } catch(Exception e){ return false; }
  }

  private static Calendar calAt(int y, int mo, int d, int h, int mi, TimeZone tz){
    Calendar c = Calendar.getInstance(tz);
    c.clear();
    c.set(y, mo - 1, d, h, mi, 0);
    return c;
  }

  private static int daysBetween(int y1, int m1, int d1, int y2, int m2, int d2, TimeZone tz){
    Calendar a = calAt(y1, m1, d1, 0, 0, tz);
    Calendar b = calAt(y2, m2, d2, 0, 0, tz);
    return (int) Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0);
  }

  private static String formatDateTimeLabel(Calendar now, Calendar target, boolean allDay, String hint){
    int diff = daysBetween(
        now.get(Calendar.YEAR), now.get(Calendar.MONTH)+1, now.get(Calendar.DAY_OF_MONTH),
        target.get(Calendar.YEAR), target.get(Calendar.MONTH)+1, target.get(Calendar.DAY_OF_MONTH),
        now.getTimeZone());
    String datePart;
    if(diff == 0) datePart = "오늘";
    else if(diff == 1) datePart = "내일";
    else if(diff == 2) datePart = "모레";
    else {
      int ty = target.get(Calendar.YEAR), tm = target.get(Calendar.MONTH) + 1, td = target.get(Calendar.DAY_OF_MONTH);
      String dow = DOW_KO[target.get(Calendar.DAY_OF_WEEK)];
      if(ty != now.get(Calendar.YEAR)) datePart = ty + "년 " + tm + "월 " + td + "일";
      else datePart = tm + "월 " + td + "일(" + dow.charAt(0) + ")";
    }
    if(allDay) return datePart;
    int h = target.get(Calendar.HOUR_OF_DAY);
    int mi = target.get(Calendar.MINUTE);
    String mer = h < 12 ? "오전" : "오후";
    int h12 = h % 12; if(h12 == 0) h12 = 12;
    String timePart = mer + " " + h12 + "시" + (mi > 0 ? " " + mi + "분" : "");
    return datePart + " " + timePart;
  }

  // ================= 장소 =================
  private static void extractPlace(String text, boolean[] masked, Parsed out){
    Matcher mExit = P_PLACE_EXIT.matcher(text);
    while(mExit.find()){
      if(isMasked(masked, mExit.start(), mExit.end())) continue;
      String p = mExit.group().trim();
      if(!NON_PLACE_WORDS.contains(p)){
        out.place = p;
        return;
      }
    }

    Matcher mSuf = P_PLACE_SUFFIX.matcher(text);
    while(mSuf.find()){
      int st = mSuf.start(1), en = mSuf.end(2) > 0 ? mSuf.end(2) : mSuf.end(1);
      if(isMasked(masked, st, en)) continue;
      String core = mSuf.group(1);
      String pos = mSuf.group(2);
      if(core == null || core.isEmpty()) continue;
      if(core.length() == 1 && (pos == null || pos.isEmpty())) continue;
      if(NON_PLACE_WORDS.contains(core)) continue;
      String prefix = findPrecedingModifier(text, st, masked);
      String full = (prefix.isEmpty() ? "" : prefix + " ") + core + (pos == null ? "" : pos);
      out.place = full.replaceAll("\\s+", " ").trim();
      return;
    }

    Matcher mLoc = P_PLACE_LOC.matcher(text);
    while(mLoc.find()){
      int st = mLoc.start(1), en = mLoc.end(1);
      if(isMasked(masked, st, en)) continue;
      String cand = mLoc.group(1).trim();
      String baseWord = cand.split("\\s+")[0];
      if(baseWord.length() < 2) continue;
      if(NON_PLACE_WORDS.contains(baseWord) || NON_PLACE_WORDS.contains(cand)) continue;
      out.place = cand;
      return;
    }
  }

  private static String findPrecedingModifier(String text, int startIdx, boolean[] masked){
    if(startIdx <= 1) return "";
    int end = startIdx;
    while(end > 0 && text.charAt(end - 1) == ' ') end--;
    if(end == startIdx || end == 0) return "";
    int i = end - 1;
    while(i >= 0 && text.charAt(i) != ' ' && text.charAt(i) != ',' && text.charAt(i) != '·') i--;
    int wordStart = i + 1;
    if(isMasked(masked, wordStart, end)) return "";
    String w = text.substring(wordStart, end).trim();
    if(w.length() < 2 || w.length() > 10) return "";
    if(!w.matches("[가-힣A-Za-z0-9]+")) return "";
    if(MODIFIER_STOP.contains(w) || NON_PLACE_WORDS.contains(w)) return "";
    if(w.endsWith("은") || w.endsWith("는") || w.endsWith("이") || w.endsWith("가") || w.endsWith("을") || w.endsWith("를") || w.endsWith("에") || w.endsWith("랑") || w.endsWith("하고")) return "";
    return w;
  }
}
