package kr.newniverse.memo;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.*;

/** v9: 일정 말에 교육·수업·강의·연수·출장·행사 추가. 지금은 2026-12-16(수) 10:00 (Asia/Seoul) */
public class EventCueV9Test {
  static TimeZone old;
  @BeforeClass public static void tz(){ old=TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul")); }
  @AfterClass public static void untz(){ TimeZone.setDefault(old); }
  static long ms(int y,int mo,int d,int h,int mi){ Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul")); c.clear(); c.set(y,mo-1,d,h,mi,0); return c.getTimeInMillis(); }
  static final long NOW=ms(2026,12,16,10,0);

  @Test public void reportedSentenceGoesToCalendarThreeDays(){
    ApptPhrase.Hit a=ApptPhrase.find("내년 1월 6일 7일 8일 교육",NOW);
    assertNotNull("교육은 이제 일정 말",a);
    assertEquals(ms(2027,1,6,9,0),a.when.when);
    assertNotNull(a.calStarts); assertEquals(3,a.calStarts.length);
    assertEquals(ms(2027,1,6,9,0),a.calStarts[0]);
    assertEquals(ms(2027,1,7,9,0),a.calStarts[1]);
    assertEquals(ms(2027,1,8,9,0),a.calStarts[2]);
    assertTrue(a.allDay);
    assertEquals("교육",a.title);
    assertTrue(a.line(),a.line().startsWith("달력에 넣음 · 2027년 1월 6일 (수) · 8일 (금)까지 교육"));
    // 알림은 첫날만
    TimePhrase.Hit h=TimePhrase.find("내년 1월 6일 7일 8일 교육",NOW);
    assertNotNull(h); assertFalse(h.past);
    assertEquals(ms(2027,1,6,9,0),h.when);
    assertTrue(h.confirmSet().contains("알림은 첫날로 맞췄어요"));
  }

  @Test public void newCuesWithDateAreEvents(){
    for(String s:new String[]{"12월 20일 출장","1월 6일 연수","내일 행사","다음주 화요일 강의","내일 오후 3시 수업","27.1.6 교육"}){
      ApptPhrase.Hit a=ApptPhrase.find(s,NOW);
      assertNotNull("일정이어야 해요: "+s,a);
      assertFalse(a.lunar);
    }
    assertEquals(ms(2027,1,6,9,0),ApptPhrase.find("27.1.6 교육",NOW).when.when);
  }

  @Test public void cueWithoutDateIsNotEvent(){
    for(String s:new String[]{"교육비 입금","행사 사진 정리","수업 준비물","강의 자료","출장 준비","연수 신청서"}){
      assertNull("날짜가 없으면 일정이 아니에요: "+s,ApptPhrase.find(s,NOW));
    }
  }

  @Test public void pastTenseIsNotEvent(){
    for(String s:new String[]{"출장 다녀왔어","어제 교육 들었어","지난주 행사 다녀왔다","출장 다녀왔어 12월 10일"}){
      assertNull("과거형이면 일정이 아니에요: "+s,ApptPhrase.find(s,NOW));
    }
  }

  @Test public void compoundWordsAreNotCues(){
    for(String s:new String[]{"내일 교육비 입금","다음주 수업료 내기","내일 출장비 정산","모레 행사장 청소","내일 연수원 서류"}){
      assertNull("일정 말이 아니에요: "+s,ApptPhrase.find(s,NOW));
    }
  }
}
