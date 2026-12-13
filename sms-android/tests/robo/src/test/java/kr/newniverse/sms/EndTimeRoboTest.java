package kr.newniverse.sms;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.provider.CalendarContract.Events;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowContentResolver;
import java.util.*;

/**
 * v16: 끝나는 시간 — 진짜 CalStore 가 가짜 달력 제공자에 쓰는 DTSTART·DTEND 를 확인.
 * (v15 까지는 일정을 고치면 끝이 시작+30분으로 줄고, 변경을 취소해도 원래 끝으로 못 돌아왔음)
 */
@RunWith(RobolectricTestRunner.class)
public class EndTimeRoboTest {
  static final Map<Long, ContentValues> EV = new LinkedHashMap<>(); static long seq = 500;
  public static class CalProv extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
      MatrixCursor c = new MatrixCursor(p == null ? new String[]{"_id"} : p);
      if (u.getPath().startsWith("/calendars")) { Object[] v = new Object[c.getColumnCount()]; v[0] = 1L; c.addRow(v); }
      return c; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) {
      if (u.getPath().startsWith("/events")) { long id = ++seq; EV.put(id, new ContentValues(v)); return ContentUris.withAppendedId(u, id); }
      return ContentUris.withAppendedId(u, 1); }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) {
      ContentValues e = EV.get(ContentUris.parseId(u)); if (e == null) return 0; e.putAll(v); return 1; }
  }
  static long kst(int y, int mo, int d, int h, int mi) { return CalV5Test.ms(y, mo, d, h, mi); }
  static final long AT = kst(2026, 11, 26, 12, 0);
  static final String SCH = "0548401114";
  android.app.Application app;

  @Before public void setUp() {
    app = RuntimeEnvironment.getApplication(); EV.clear();
    shadowOf(app).grantPermissions(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR);
    ShadowContentResolver.registerProviderInternal("com.android.calendar", Robolectric.buildContentProvider(CalProv.class).create("com.android.calendar").get());
  }
  CalLogic.Out put(String body) {
    ApptParser.R r = ApptParser.parse(body, AT, null, SCH); assertNotNull("문자를 일정으로 읽음: " + body, r);
    return CalLogic.apply(new CalStore(app), r, SCH, true); }
  void assertEv(long id, long start, long end) {
    ContentValues v = EV.get(id); assertNotNull("달력에 있음", v);
    assertEquals("DTSTART", start, (long) v.getAsLong(Events.DTSTART));
    assertEquals("DTEND", end, (long) v.getAsLong(Events.DTEND)); }

  @Test public void change_keepsLength_andUndoRestoresEnd() {
    CalLogic.Out a = put("[길주중학교]\n행사 일시: 2026. 12. 5.(토) 16:00 ~ 18:00\n장소: 강당");
    assertEquals("add", a.op); long id = a.e.id;
    assertEv(id, kst(2026, 12, 5, 16, 0), kst(2026, 12, 5, 18, 0));
    CalLogic.Out d = put("[길주중학교] 12/5 16:00 행사가 12/6 10:00로 변경되었습니다");
    assertEquals("update", d.op);
    assertEv(id, kst(2026, 12, 6, 10, 0), kst(2026, 12, 6, 12, 0)); // v15: 10:00 ~ 10:30
    CalLogic.undo(new CalStore(app), "update", d.e.copy(), d.prev.copy());
    assertEv(id, kst(2026, 12, 5, 16, 0), kst(2026, 12, 5, 18, 0)); // v15: 16:00 ~ 16:30
  }
  @Test public void change_withoutEnd_placeGivesOneHour() {
    CalLogic.Out a = put("[안동시보건소] 12월 12일(토) 10:00 방문 예약 확인\n장소: 2층 예방접종실");
    long id = a.e.id; assertEv(id, kst(2026, 12, 12, 10, 0), kst(2026, 12, 12, 11, 0));
    put("[안동시보건소] 12/12 10:00 예약이 12/13 11:00로 변경되었습니다");
    assertEv(id, kst(2026, 12, 13, 11, 0), kst(2026, 12, 13, 12, 0)); // v15: 11:00 ~ 11:30
  }
  @Test public void change_noEnd_noPlace_staysThirtyMinutes() {
    CalLogic.Out a = put("[안동병원] 장준혁님 12월 9일(수) 14:30 진료 예약되었습니다");
    long id = a.e.id; assertEv(id, kst(2026, 12, 9, 14, 30), kst(2026, 12, 9, 15, 0));
    put("[안동병원] 12/9 14:30 예약이 12/10 09:00로 변경되었습니다");
    assertEv(id, kst(2026, 12, 10, 9, 0), kst(2026, 12, 10, 9, 30));
  }
  @Test public void hospital_endAfterTilde_isWritten_andKeptOnChange() {
    CalLogic.Out a = put("[안동병원] 장준혁님 12월 9일(수) 14:00~15:30 진료 예약되었습니다");
    long id = a.e.id; assertEv(id, kst(2026, 12, 9, 14, 0), kst(2026, 12, 9, 15, 30)); // v15: 14:00 ~ 14:30
    put("[안동병원] 12/9 14:00 예약이 12/10 09:00로 변경되었습니다");
    assertEv(id, kst(2026, 12, 10, 9, 0), kst(2026, 12, 10, 10, 30));
  }
  @Test public void changeMessageWithNewEnd_usesIt_andUndoRestores() {
    CalLogic.Out a = put("[안동병원] 장준혁님 12월 9일(수) 14:00~15:30 진료 예약되었습니다");
    long id = a.e.id;
    CalLogic.Out d = put("[안동병원] 12/9 14:00 예약이 12/10 09:00~09:40로 변경되었습니다");
    assertEv(id, kst(2026, 12, 10, 9, 0), kst(2026, 12, 10, 9, 40));
    CalLogic.undo(new CalStore(app), "update", d.e.copy(), d.prev.copy());
    assertEv(id, kst(2026, 12, 9, 14, 0), kst(2026, 12, 9, 15, 30));
  }
  @Test public void koreanHourEnd_isWritten() {
    CalLogic.Out a = put("[길주중학교]\n행사 일시: 2026. 12. 5.(토) 오후 2시 ~ 4시\n장소: 강당");
    assertEv(a.e.id, kst(2026, 12, 5, 14, 0), kst(2026, 12, 5, 16, 0)); // v15: 끝을 못 읽어 14:00 ~ 15:00
  }
}
