package kr.newniverse.memo;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.*;

/** v8: 연도 말(내년·27년·2027년…)과 여러 날. 지금은 2026-12-16(수) 10:00 (Asia/Seoul) */
public class YearPhraseTest {
  static TimeZone old;
  @BeforeClass public static void tz(){ old=TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul")); }
  @AfterClass public static void untz(){ TimeZone.setDefault(old); }
  static long ms(int y,int mo,int d,int h,int mi){ Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul")); c.clear(); c.set(y,mo-1,d,h,mi,0); return c.getTimeInMillis(); }
  static final long NOW=ms(2026,12,16,10,0);

  static TimePhrase.Hit at(String text,long want){ return at(text,NOW,want); }
  static TimePhrase.Hit at(String text,long now,long want){
    TimePhrase.Hit h=TimePhrase.find(text,now);
    assertNotNull("‘"+text+"’ 를 읽어야 해요",h);
    assertFalse("‘"+text+"’ 는 지난 때가 아니어야 해요",h.past);
    assertEquals("‘"+text+"’ → "+want+" 인데 "+h.when,want,h.when);
    return h;
  }
  static TimePhrase.Hit past(String text,long want){
    TimePhrase.Hit h=TimePhrase.find(text,NOW);
    assertNotNull("‘"+text+"’ 를 읽어야 해요",h);
    assertTrue("‘"+text+"’ 는 이미 지난 때여야 해요",h.past);
    assertEquals("‘"+text+"’ → "+want+" 인데 "+h.when,want,h.when);
    return h;
  }
  static void none(String text){ assertNull("‘"+text+"’ 는 때로 치면 안 돼요",TimePhrase.find(text,NOW)); }
  static void days(TimePhrase.Hit h,long... want){
    assertNotNull("여러 날이어야 해요",h.days);
    assertEquals(want.length,h.days.length);
    for(int k=0;k<want.length;k++) assertEquals("날 "+k,want[k],h.days[k]);
  }

  @Test public void nowIsWednesday(){ assertEquals(Calendar.WEDNESDAY,TimePhrase.cal(NOW).get(Calendar.DAY_OF_WEEK)); }

  /** 대표님 제보 문장 */
  @Test public void reportedSentence(){
    TimePhrase.Hit h=at("내년 1월 6일 7일 8일 교육",ms(2027,1,6,9,0));
    days(h,ms(2027,1,6,9,0),ms(2027,1,7,9,0),ms(2027,1,8,9,0));
    String c=h.confirmSet();
    assertTrue(c,c.startsWith("2027년 1월 6일 (수) 오전 9:00 알림 맞춤 · 8일 (금)까지"));
    assertTrue(c,c.contains("알림은 첫날로 맞췄어요"));
    assertEquals("교육",TimePhrase.stripTime("내년 1월 6일 7일 8일 교육"));
    // ‘교육’은 달력 일정 말이 아니라서 알림만 (전처럼)
    assertNull(ApptPhrase.find("내년 1월 6일 7일 8일 교육",NOW));
  }

  @Test public void yearWords(){
    at("27년 1월 6일",ms(2027,1,6,9,0));
    at("'27년 1월 6일",ms(2027,1,6,9,0));
    at("’27년 1월 6일",ms(2027,1,6,9,0));
    TimePhrase.Hit h=at("2027년 1월 6일 오후 2시",ms(2027,1,6,14,0));
    assertTrue(h.confirmSet().startsWith("2027년 1월 6일 (수) 오후 2:00 알림 맞춤"));
    at("내년 1월 6일",ms(2027,1,6,9,0));
    at("내년에 1월 6일",ms(2027,1,6,9,0));
    at("다음 해 1월 6일",ms(2027,1,6,9,0));
    at("다음해 1월 6일",ms(2027,1,6,9,0));
    at("담해 1월 6일",ms(2027,1,6,9,0));
    h=at("후년 1월 6일",ms(2028,1,6,9,0));
    assertTrue(h.confirmSet().startsWith("2028년 1월 6일 (목)"));
    at("내후년 1월 6일",ms(2028,1,6,9,0));
    at("올해 12월 30일",ms(2026,12,30,9,0));
    at("금년 12월 30일",ms(2026,12,30,9,0));
    past("올해 1월 6일",ms(2026,1,6,9,0));   // 올해라고 했으니 내년으로 넘기지 않음
    h=past("작년 1월 6일",ms(2025,1,6,9,0));
    assertTrue(h.confirmPast().startsWith("2025년 1월 6일 (월)"));
    past("지난해 1월 6일",ms(2025,1,6,9,0));
  }

  @Test public void numericYearDates(){
    at("2027.1.6 교육",ms(2027,1,6,9,0));
    at("27.1.6",ms(2027,1,6,9,0));
    at("2027-01-06",ms(2027,1,6,9,0));
    at("2027/1/6",ms(2027,1,6,9,0));
    none("2027년 2월 29일"); // 없는 날
  }

  @Test public void yearlessRollsToNextYearOnlyWhenLongPast(){
    TimePhrase.Hit h=at("1월 6일 교육",ms(2027,1,6,9,0));
    assertTrue(h.rolledYear);
    assertTrue(h.confirmSet().contains("올해는 이미 지나 내년으로 정했어요"));
    assertTrue(h.confirmSet().startsWith("2027년 1월 6일 (수)"));
    at("12월 20일",ms(2026,12,20,9,0));
    past("12월 10일",ms(2026,12,10,9,0));   // 엿새 전: 전처럼 지난 때
    past("11월 20일",ms(2026,11,20,9,0));   // 45일 안
    past("11월 6일",ms(2026,11,6,9,0));       // 40일 전 → 그대로 지난 때
    at("10월 20일",ms(2027,10,20,9,0));     // 45일 넘게 지남 → 내년
    // 과거형이면 넘기지 않음
    none("1월 6일 교육 갔어");
    h=TimePhrase.find("1월 6일 교육 갔어요 알려줘",NOW);
    assertNotNull(h); assertTrue(h.past); assertEquals(ms(2026,1,6,9,0),h.when);
  }

  @Test public void yearStartAndEnd(){
    at("1월 6일 교육",ms(2027,1,3,10,0),ms(2027,1,6,9,0));     // 연초, 아직 안 옴
    TimePhrase.Hit h=TimePhrase.find("1월 6일 교육",ms(2027,1,10,10,0)); // 연초, 막 지남 → 지난 때
    assertNotNull(h); assertTrue(h.past); assertEquals(ms(2027,1,6,9,0),h.when);
    at("12월 20일",ms(2027,1,10,10,0),ms(2027,12,20,9,0));
    at("1월 6일",ms(2026,12,31,23,0),ms(2027,1,6,9,0));         // 연말
    at("내년 1월 6일",ms(2027,1,3,10,0),ms(2028,1,6,9,0));      // 내년 = 쓴 해 + 1
  }

  @Test public void durationIsNotADate(){
    none("앞으로 3년");
    none("27년 동안");
    none("3년 동안 일했어");
    none("27년생");
    none("2027년");
    none("내년");
  }

  @Test public void multiDayForms(){
    TimePhrase.Hit h=at("내년 1월 6~8일 교육",ms(2027,1,6,9,0));
    days(h,ms(2027,1,6,9,0),ms(2027,1,7,9,0),ms(2027,1,8,9,0));
    h=at("1월 6일부터 8일까지 교육",ms(2027,1,6,9,0));
    days(h,ms(2027,1,6,9,0),ms(2027,1,7,9,0),ms(2027,1,8,9,0));
    assertEquals("교육",TimePhrase.stripTime("1월 6일부터 8일까지 교육"));
    h=at("1월 6일~8일 오후 2시",ms(2027,1,6,14,0));
    days(h,ms(2027,1,6,14,0),ms(2027,1,7,14,0),ms(2027,1,8,14,0));
    h=at("12월 30일 31일 1월 아님",ms(2026,12,30,9,0));
    days(h,ms(2026,12,30,9,0),ms(2026,12,31,9,0));
    h=at("1월 6일, 8일 교육",ms(2027,1,6,9,0));
    days(h,ms(2027,1,6,9,0),ms(2027,1,8,9,0));
    // ‘7일 뒤’는 여러 날이 아님
    h=TimePhrase.find("3일 뒤 오후 2시",NOW); assertNotNull(h); assertNull(h.days);
  }

  @Test public void multiDayGoesToCalendarOnePerDay(){
    ApptPhrase.Hit a=ApptPhrase.find("1월 6일 7일 8일 교육 일정",NOW);
    assertNotNull(a);
    assertEquals(ms(2027,1,6,9,0),a.when.when);
    assertNotNull(a.calStarts); assertEquals(3,a.calStarts.length);
    assertEquals(ms(2027,1,7,9,0),a.calStarts[1]);
    assertEquals(ms(2027,1,8,9,0),a.calStarts[2]);
    assertTrue(a.allDay);
    assertEquals("교육 일정",a.title);
    String l=a.line();
    assertTrue(l,l.startsWith("달력에 넣음 · 2027년 1월 6일 (수) · 8일 (금)까지 교육 일정"));
    assertTrue(l,l.contains("3일 모두 하루씩 넣었어요"));
    a=ApptPhrase.find("내년 1월 6일 오후 2시 회의",NOW);
    assertNotNull(a);
    assertEquals("달력에 넣음 · 2027년 1월 6일 (수) 오후 2:00 회의",a.line());
  }

  @Test public void existingRulesUnchanged(){
    at("다음주 목요일 2시 미팅",ms(2026,12,24,14,0));
    at("이번주 일요일 12시",ms(2026,12,20,12,0));
    at("내일 아침 9시",ms(2026,12,17,9,0));
    at("토요일 10시",ms(2026,12,19,10,0));
    ApptPhrase.Hit a=ApptPhrase.find("음력 12월 4일 아부지 생신",NOW);
    assertNotNull(a); assertTrue(a.lunar);
    assertEquals(ms(2027,1,11,0,0),a.when.when);
    assertEquals("달력에 넣음 · 1월 11일 (월) 아버지 생신 (음 12.4) · 앞으로 20년 · 전날 오전 9시 알림",a.line());
    a=ApptPhrase.find("내년 음력 3월 5일 어머니 생신",NOW);
    assertNotNull(a); assertTrue(a.lunar); // 음력은 전처럼 다가오는 양력
  }

  @Test public void listLabelsShowYearWhenNotThisYear(){
    int ty=Calendar.getInstance().get(Calendar.YEAR);
    String a=TimePhrase.confirmWhenYear(ms(ty+1,1,6,9,0));
    assertTrue(a,a.startsWith((ty+1)+"년 1월 6일"));
    assertTrue(TimePhrase.confirmDateYear(ms(ty+1,1,6,0,0)).startsWith((ty+1)+"년"));
    assertFalse(TimePhrase.confirmDateYear(ms(ty,1,6,0,0)).contains("년"));
    Note n=new Note(); n.remindAt=ms(ty+1,1,6,9,0);
    try{ assertTrue(n.toView().getString("remindLabel").startsWith((ty+1)+"년")); }catch(Exception e){ fail(e.toString()); }
  }
}
