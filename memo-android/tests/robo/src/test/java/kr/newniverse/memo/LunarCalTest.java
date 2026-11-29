package kr.newniverse.memo;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.*;

/**
 * 런처(kcal.js) 표·한국천문연구원 달력자료(2026~2028)와 같은 음력 변환인지,
 * 윤달·작은달 30일·음력 12월이 다음 해 양력으로 넘어가는지 확인해요.
 */
public class LunarCalTest {
  static TimeZone old;
  @BeforeClass public static void tz(){ old=TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul")); }
  @AfterClass public static void untz(){ TimeZone.setDefault(old); }

  static long ms(int y,int mo,int d){ return LunarCal.midnight(y,mo,d); }
  static String iso(long t){
    Calendar c=LunarCal.seoul(t);
    return String.format("%04d-%02d-%02d",c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DATE));
  }
  static String lab(int y,int mo,int d){
    LunarCal.Day L=LunarCal.solarToLunar(ms(y,mo,d));
    assertNotNull("표에 있어야 해요 "+y+"-"+mo+"-"+d,L);
    return (L.leap?"윤":"")+L.lm+"/"+L.ld;
  }

  @Test public void matchesKasiAndLauncherKnownDates(){
    assertEquals("2026-02-17",iso(LunarCal.lunarToSolar(2026,1,1,false)));
    assertEquals("12/29",lab(2026,2,16)); // 음력 2025/12/29 그믐
    assertEquals("1/1",lab(2026,2,17));
    assertEquals("12/30",lab(2027,2,6));
    assertEquals("12/30",lab(2028,1,26));
    assertEquals("5/30",lab(2028,6,22));
    assertEquals("윤5/1",lab(2028,6,23));
    assertEquals("윤5/29",lab(2028,7,21));
    assertEquals("6/1",lab(2028,7,22));
    assertEquals("12/7",lab(2030,12,31));
    assertEquals(ms(2027,1,11),LunarCal.lunarToSolar(2026,12,4,false).longValue());
    assertEquals(ms(2026,4,21),LunarCal.lunarToSolar(2026,3,5,false).longValue());
    assertEquals(ms(2026,11,10),LunarCal.lunarToSolar(2026,10,2,false).longValue());
  }

  @Test public void leapAndShortMonthClampLikeLauncher(){
    LunarCal.Occ a=LunarCal.solarFor(5,30,true,2028);
    assertEquals("2028-07-21",iso(a.start)); // 윤5월은 29일까지 → 29일
    assertTrue(a.adj); assertFalse(a.leapAdj); assertTrue(a.leapMonth);
    LunarCal.Occ b=LunarCal.solarFor(5,30,true,2027);
    assertEquals("2027-07-03",iso(b.start)); // 윤달 없는 해는 평달 5/30 없고 5/29
    assertTrue(b.adj); assertTrue(b.leapAdj); assertFalse(b.leapMonth);
    LunarCal.Occ c=LunarCal.solarFor(12,30,false,2025);
    assertEquals("2026-02-16",iso(c.start)); // 작은달 12/29
    assertTrue(c.adj);
  }

  @Test public void lunarDecemberFallsInNextSolarYear(){
    assertEquals("2027-01-11",iso(LunarCal.lunarToSolar(2026,12,4,false)));
    List<LunarCal.Occ> o=LunarCal.occurrences(12,4,false,ms(2026,11,29),3);
    assertEquals("2027-01-11",iso(o.get(0).start));
    assertEquals(2026,o.get(0).ly);
    assertEquals(3,o.size());
  }

  @Test public void roundTripOverTable(){
    Calendar c=LunarCal.ymd(20251120);
    Calendar end=LunarCal.ymd(20480214);
    end.add(Calendar.DATE,28);
    int n=0;
    while(!c.after(end)){
      LunarCal.Day L=LunarCal.solarToLunar(c.getTimeInMillis());
      assertNotNull("변환 실패 "+iso(c.getTimeInMillis()),L);
      Long back=LunarCal.lunarToSolar(L.ly,L.lm,L.ld,L.leap);
      assertNotNull(back);
      assertEquals("왕복 "+iso(c.getTimeInMillis()),iso(c.getTimeInMillis()),iso(back));
      c.add(Calendar.DATE,1); n++;
    }
    assertTrue(n>7000);
  }
}
