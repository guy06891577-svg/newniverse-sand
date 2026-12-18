package kr.newniverse.phone;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.*;

/** v12 통화 복창 자동 분류 파서 단위 시험 (시간/날짜 · 장소 · 입금/금액 · 45일 롤오버 · 오탐 방지) */
public class V12MemoParserTest {
  static final TimeZone KST = TimeZone.getTimeZone("Asia/Seoul");
  static long at(int y, int mo, int d, int h, int mi){
    Calendar c = Calendar.getInstance(KST); c.clear(); c.set(y, mo - 1, d, h, mi, 0); return c.getTimeInMillis();
  }
  static Calendar cal(long ms){ Calendar c = Calendar.getInstance(KST); c.setTimeInMillis(ms); return c; }

  // 기준 시각: 2026-12-18 (금) 16:50
  static final long NOW = at(2026, 12, 18, 16, 50);

  @Test public void t01_fullRecapTomorrowStationDeposit(){
    MemoParser.Parsed p = MemoParser.parse("내일 오후 3시 안동역 앞 5만 원 입금", NOW, KST);
    assertTrue(p.hasTime); assertFalse(p.allDay);
    assertEquals(at(2026, 12, 19, 15, 0), p.whenMs);
    assertEquals("내일 오후 3시", p.timeLabel);
    assertEquals("안동역 앞", p.place);
    assertEquals("5만 원 입금", p.money);
    assertEquals(50_000L, p.moneyWon);
    assertEquals("입금", p.moneyKind);
  }

  @Test public void t02_weekdayTimeHospital(){
    // 기준이 금요일 16:50 → 금요일 10시 30분은 이미 지났으므로 다음 주 금요일(12/25) 10:30
    MemoParser.Parsed p = MemoParser.parse("금요일 10시 30분 병원", NOW, KST);
    assertTrue(p.hasTime); assertFalse(p.allDay);
    assertEquals(at(2026, 12, 25, 10, 30), p.whenMs);
    assertEquals("병원", p.place);
    assertEquals("", p.money);
  }

  @Test public void t03_jan6RolloverOver45DaysClientTransfer(){
    // 2026-12-18 기준 1월 6일은 346일 과거(>45일) → 2027-01-06으로 롤오버
    MemoParser.Parsed p = MemoParser.parse("1월 6일 거래처 20만원 송금", NOW, KST);
    assertTrue(p.hasTime); assertTrue(p.allDay);
    Calendar c = cal(p.whenMs);
    assertEquals(2027, c.get(Calendar.YEAR));
    assertEquals(1, c.get(Calendar.MONTH) + 1);
    assertEquals(6, c.get(Calendar.DAY_OF_MONTH));
    assertTrue(p.timeLabel.contains("2027년 1월 6일"));
    assertEquals("거래처", p.place);
    assertEquals("20만 원 송금", p.money);
    assertEquals(200_000L, p.moneyWon);
  }

  @Test public void t04_within45DaysPastStaysCurrentYear(){
    // 2026-12-18 기준 12월 1일은 17일 과거(<=45일) → 2026년 유지
    MemoParser.Parsed p = MemoParser.parse("12월 1일 정산 확인", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals(2026, cal(p.whenMs).get(Calendar.YEAR));
    assertEquals(12, cal(p.whenMs).get(Calendar.MONTH) + 1);
    assertEquals(1, cal(p.whenMs).get(Calendar.DAY_OF_MONTH));
  }

  @Test public void t05_exact45DaysBoundary(){
    // 2026-12-18 - 45일 = 2026-11-03 (45일 이내는 올해 유지), 46일 전인 11월 2일은 내년으로 롤오버
    MemoParser.Parsed p45 = MemoParser.parse("11월 3일 확인", NOW, KST);
    assertEquals(2026, cal(p45.whenMs).get(Calendar.YEAR));
    MemoParser.Parsed p46 = MemoParser.parse("11월 2일 확인", NOW, KST);
    assertEquals(2027, cal(p46.whenMs).get(Calendar.YEAR));
  }

  @Test public void t06_explicitYear2027AndShort27(){
    MemoParser.Parsed p1 = MemoParser.parse("2027년 2월 14일 오전 9시 시청", NOW, KST);
    assertEquals(at(2027, 2, 14, 9, 0), p1.whenMs);
    assertEquals("시청", p1.place);
    MemoParser.Parsed p2 = MemoParser.parse("27년 3월 5일 안동시청", NOW, KST);
    assertEquals(2027, cal(p2.whenMs).get(Calendar.YEAR));
    assertEquals("안동시청", p2.place);
  }

  @Test public void t07_isoDotDateAndColonTime(){
    MemoParser.Parsed p = MemoParser.parse("2027.1.10 14:30 강남역 2번 출구", NOW, KST);
    assertTrue(p.hasTime); assertFalse(p.allDay);
    assertEquals(at(2027, 1, 10, 14, 30), p.whenMs);
    assertEquals("강남역 2번 출구", p.place);
  }

  @Test public void t08_koreanWordHourHalf(){
    MemoParser.Parsed p = MemoParser.parse("모레 세시 반 카페에서 미팅", NOW, KST);
    assertTrue(p.hasTime); assertFalse(p.allDay);
    assertEquals(at(2026, 12, 20, 15, 30), p.whenMs);
    assertEquals("카페", p.place);
  }

  @Test public void t09_nextWeekWeekday(){
    // 2026-12-18(금) 기준 다음 주 화요일 = 2026-12-22
    MemoParser.Parsed p = MemoParser.parse("다음 주 화요일 오전 11시 사무실 방문", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals(at(2026, 12, 22, 11, 0), p.whenMs);
    assertEquals("사무실", p.place);
  }

  @Test public void t10_relativeMinutesAndHours(){
    MemoParser.Parsed p1 = MemoParser.parse("30분 뒤 다시 연락", NOW, KST);
    assertTrue(p1.hasTime);
    assertEquals(at(2026, 12, 18, 17, 20), p1.whenMs);
    MemoParser.Parsed p2 = MemoParser.parse("2시간 후 공장으로 출발", NOW, KST);
    assertTrue(p2.hasTime);
    assertEquals(at(2026, 12, 18, 18, 50), p2.whenMs);
    assertEquals("공장", p2.place);
  }

  @Test public void t11_timeOnlyTodayFutureAndPastRollToTomorrow(){
    // NOW=16:50 → 오후 6시는 오늘 18:00
    MemoParser.Parsed p1 = MemoParser.parse("오후 6시 식당", NOW, KST);
    assertEquals(at(2026, 12, 18, 18, 0), p1.whenMs);
    assertEquals("식당", p1.place);
    // NOW=16:50 → 오전 10시는 이미 지났으므로 내일 10:00
    MemoParser.Parsed p2 = MemoParser.parse("오전 10시 은행", NOW, KST);
    assertEquals(at(2026, 12, 19, 10, 0), p2.whenMs);
    assertEquals("은행", p2.place);
  }

  @Test public void t12_compoundMoneyAmounts(){
    MemoParser.Parsed p1 = MemoParser.parse("3만 5천원 이체", NOW, KST);
    assertEquals(35_000L, p1.moneyWon);
    assertEquals("3만 5천 원 이체", p1.money);
    MemoParser.Parsed p2 = MemoParser.parse("150,000원 결제 완료", NOW, KST);
    assertEquals(150_000L, p2.moneyWon);
    assertEquals("15만 원 결제", p2.money);
    MemoParser.Parsed p3 = MemoParser.parse("계약금 50만원", NOW, KST);
    assertEquals(500_000L, p3.moneyWon);
    assertEquals("50만 원 계약금", p3.money);
    MemoParser.Parsed p4 = MemoParser.parse("12,500원 정산", NOW, KST);
    assertEquals(12_500L, p4.moneyWon);
    assertEquals("12,500원 정산", p4.money);
  }

  @Test public void t13_moneyWithoutWonWhenFollowedByAction(){
    MemoParser.Parsed p = MemoParser.parse("내일 5만 입금", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals(50_000L, p.moneyWon);
    assertEquals("5만 원 입금", p.money);
  }

  @Test public void t14_moneyEokUnit(){
    MemoParser.Parsed p = MemoParser.parse("1억 2천만원 잔금", NOW, KST);
    assertEquals(120_000_000L, p.moneyWon);
    assertEquals("1억 2000만 원 잔금", p.money);
  }

  @Test public void t15_placeWithModifierAndPosition(){
    MemoParser.Parsed p = MemoParser.parse("내일 오전 10시 서울 아산병원 1층 로비", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals("서울 아산병원 1층 로비", p.place);
  }

  @Test public void t16_placeLocativeParticle(){
    MemoParser.Parsed p = MemoParser.parse("내일 오후 2시 명동에서 만나기로", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals("명동", p.place);
  }

  @Test public void t17_falsePositiveGuard_pastTenseIgnored(){
    MemoParser.Parsed p = MemoParser.parse("어제 오후 3시에 통화한 건 확인함", NOW, KST);
    assertFalse("어제는 미래 일정으로 잡지 않음", p.hasTime);
  }

  @Test public void t18_falsePositiveGuard_durationNotClockTime(){
    MemoParser.Parsed p = MemoParser.parse("3시간 동안 작업해야 함", NOW, KST);
    assertFalse("3시간은 시각이 아니라 기간", p.hasTime);
  }

  @Test public void t19_falsePositiveGuard_phoneNumberNotTimeOrMoney(){
    MemoParser.Parsed p = MemoParser.parse("담당자 번호 010-1234-5678 다시 연락", NOW, KST);
    assertFalse(p.hasTime);
    assertEquals("", p.money);
    assertEquals("", p.place);
    assertFalse(p.any());
  }

  @Test public void t20_falsePositiveGuard_nonPlaceWithParticle(){
    MemoParser.Parsed p1 = MemoParser.parse("카톡으로 견적서 보내기", NOW, KST);
    assertEquals("", p1.place);
    MemoParser.Parsed p2 = MemoParser.parse("계좌로 입금 부탁", NOW, KST);
    assertEquals("", p2.place);
    MemoParser.Parsed p3 = MemoParser.parse("전화에서 확인함", NOW, KST);
    assertEquals("", p3.place);
  }

  @Test public void t21_falsePositiveGuard_familyAndQuantities(){
    MemoParser.Parsed p = MemoParser.parse("집사람이랑 두부 2판 주문", NOW, KST);
    assertFalse(p.hasTime);
    assertEquals("", p.place);
    assertEquals("", p.money);
    assertFalse(p.any());
  }

  @Test public void t22_noonAndMidnight(){
    MemoParser.Parsed p = MemoParser.parse("내일 정오 안동터미널", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals(at(2026, 12, 19, 12, 0), p.whenMs);
    assertEquals("안동터미널", p.place);
  }

  @Test public void t23_emptyAndNullInput(){
    assertFalse(MemoParser.parse(null, NOW, KST).any());
    assertFalse(MemoParser.parse("   ", NOW, KST).any());
  }

  @Test public void t24_invalidDateIgnored(){
    MemoParser.Parsed p = MemoParser.parse("2월 31일 회의", NOW, KST);
    assertFalse("없는 날짜는 무시", p.hasTime);
  }

  @Test public void t25_slashDateWithRollover(){
    MemoParser.Parsed p = MemoParser.parse("1/8 오전 9시 30분 우체국", NOW, KST);
    assertTrue(p.hasTime);
    assertEquals(at(2027, 1, 8, 9, 30), p.whenMs);
    assertEquals("우체국", p.place);
  }

  @Test public void t26_memoRulesAskModeAndSpamExclusion(){
    // 스팸·대표번호 제외
    assertFalse("1588", MemoRules.shouldOffer(true, 60_000, true, "1588-1234", 0, MemoRules.ASK_ALL));
    assertFalse("1577", MemoRules.shouldOffer(true, 60_000, true, "1577-0001", 0, MemoRules.ASK_ALL));
    assertFalse("1600", MemoRules.shouldOffer(true, 60_000, false, "1600-9999", 0, MemoRules.ASK_ALL));
    assertFalse("080", MemoRules.shouldOffer(true, 60_000, false, "080-123-4567", 0, MemoRules.ASK_ALL));
    assertFalse("060", MemoRules.shouldOffer(true, 60_000, false, "060-700-1234", 0, MemoRules.ASK_ALL));
    assertFalse("짧은 번호", MemoRules.shouldOffer(true, 60_000, true, "114", 0, MemoRules.ASK_ALL));
    // 설정 모드
    assertFalse("끄기", MemoRules.shouldOffer(true, 60_000, true, "010-1234-5678", 0, MemoRules.ASK_OFF));
    assertFalse("저장된 사람만 - 미저장", MemoRules.shouldOffer(true, 60_000, false, "010-1234-5678", 0, MemoRules.ASK_CONTACTS));
    assertTrue("저장된 사람만 - 저장됨", MemoRules.shouldOffer(true, 5_000, true, "010-1234-5678", 0, MemoRules.ASK_CONTACTS));
    assertTrue("켜기 - 일반 15초 이상", MemoRules.shouldOffer(true, 15_000, false, "010-1234-5678", 0, MemoRules.ASK_ALL));
    // 30일 경과 판정
    assertFalse("30일째는 아직", MemoRules.isStale(at(2026, 12, 31, 9, 0), at(2026, 12, 1, 9, 0), KST));
    assertTrue("31일째는 흐리게", MemoRules.isStale(at(2027, 1, 1, 9, 0), at(2026, 12, 1, 9, 0), KST));
  }
}
