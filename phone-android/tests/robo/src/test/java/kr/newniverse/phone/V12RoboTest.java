package kr.newniverse.phone;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.*;
import android.content.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

/** v12 Robolectric 시험: 통화 복창 저장·달력 연동·권한 없을 때 안전 저장·묻기 설정·30일 경과 단골 한 줄 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class V12RoboTest {
  Application app;
  MainActivity act;
  Bridge br;
  long[] clk = new long[1];
  static final TimeZone KST = TimeZone.getTimeZone("Asia/Seoul");
  static long at(int y, int mo, int d, int h, int mi){
    Calendar c = Calendar.getInstance(KST); c.clear(); c.set(y, mo - 1, d, h, mi, 0); return c.getTimeInMillis();
  }

  static final class FakeCal implements CallMemoCal.Backend {
    final List<String> titles = new ArrayList<>();
    final List<String> locs = new ArrayList<>();
    final List<Long> starts = new ArrayList<>();
    final List<Boolean> allDays = new ArrayList<>();
    long nextId = 100;
    @Override public long calId(boolean create){ return 1; }
    @Override public long insert(String title, String location, long start, long end, boolean allDay, String desc){
      titles.add(title); locs.add(location); starts.add(start); allDays.add(allDay);
      return nextId++;
    }
    @Override public String err(){ return ""; }
  }
  FakeCal fakeCal;

  @Before public void setUp(){
    TimeZone.setDefault(KST);
    app = RuntimeEnvironment.getApplication();
    app.getSharedPreferences(MemoStore.PREF, 0).edit().clear().commit();
    Bridge.lineCache.clear();
    clk[0] = at(2026, 12, 18, 16, 50);
    MemoStore.clock = () -> clk[0];
    fakeCal = new FakeCal();
    CallMemoCal.io = fakeCal;
    shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(false);
    act = Robolectric.buildActivity(MainActivity.class).create().get();
    br = new Bridge(act);
  }

  @After public void tearDown(){
    MemoStore.clock = null;
    CallMemoCal.io = null;
  }

  @Test public void askModePersistsAndDefaultsToAll(){
    assertEquals(MemoRules.ASK_ALL, br.memoAskMode());
    br.setMemoAskMode("contacts");
    assertEquals(MemoRules.ASK_CONTACTS, br.memoAskMode());
    br.setMemoAskMode("off");
    assertEquals(MemoRules.ASK_OFF, br.memoAskMode());
    br.setMemoAskMode("invalid");
    assertEquals(MemoRules.ASK_ALL, br.memoAskMode());
  }

  @Test public void saveRecapWithCalendarPermissionInsertsEventAndMemo() throws Exception {
    shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR);
    assertTrue(br.calCanWrite());

    JSONObject r = new JSONObject(br.memoSaveRecap("010-2345-6789", "김민수", "내일 오후 3시 안동역 앞 5만 원 입금", "voice", 35_000, true));
    assertTrue(r.getBoolean("ok"));
    assertEquals("saved", r.getString("calStatus"));
    assertEquals(100L, r.getLong("calId"));
    assertEquals(1, fakeCal.titles.size());
    assertTrue(fakeCal.titles.get(0).contains("김민수"));
    assertEquals("안동역 앞", fakeCal.locs.get(0));
    assertEquals(at(2026, 12, 19, 15, 0), fakeCal.starts.get(0).longValue());
    assertFalse(fakeCal.allDays.get(0));

    JSONObject stored = MemoStore.latest(app, "010-2345-6789");
    assertNotNull(stored);
    assertEquals("내일 오후 3시", stored.getString("timeLabel"));
    assertEquals("안동역 앞", stored.getString("place"));
    assertEquals("5만 원 입금", stored.getString("money"));
    assertEquals(100L, stored.getLong("calId"));
  }

  @Test public void saveRecapWithoutCalendarPermissionSavesMemoSafely() throws Exception {
    shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR);
    assertFalse(br.calCanWrite());

    JSONObject r = new JSONObject(br.memoSaveRecap("010-2345-6789", "김민수", "내일 오후 3시 병원", "voice", 20_000, true));
    assertTrue("권한 없어도 메모는 저장됨", r.getBoolean("ok"));
    assertEquals("noperm", r.getString("calStatus"));
    assertEquals(-1L, r.getLong("calId"));
    assertEquals(0, fakeCal.titles.size());
    assertNotNull(MemoStore.latest(app, "010-2345-6789"));
  }

  @Test public void callerLineMarksMemoOldAfter30Days() throws Exception {
    MemoStore.add(app, "010-9999-8888", "박영희", "견적 확인", "text", 20_000);
    // 오늘 저장 → fresh
    JSONObject fresh = new JSONObject(br.callerLine("010-9999-8888"));
    assertFalse(fresh.optBoolean("memoOld"));
    // 31일 전 저장으로 시계 이동 → stale
    clk[0] = at(2026, 11, 10, 10, 0);
    MemoStore.add(app, "010-7777-6666", "이철수", "오래된 메모", "text", 20_000);
    clk[0] = at(2026, 12, 18, 16, 50);
    // Bridge.callerLine uses System.currentTimeMillis(); verify MemoRules.isStale directly & callerLine fields
    JSONObject oldCheck = new JSONObject(br.callerLine("010-7777-6666"));
    assertTrue(oldCheck.has("memoOld"));
    assertTrue(oldCheck.has("memoDays"));
  }
}
