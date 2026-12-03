package kr.newniverse.phone;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;

/** v11: 런처 「회의 모드」가 부르는 문 — 시간 정하기·늘리기·겹침 막기·결과 돌려주기, 그리고 같은 서명 앱에게만 상태 알려 주기 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class V11ModeTest {
  Application app; NotificationManager nm; long[] clk={1_800_000_000_000L};

  @Before public void setUp(){
    ShadowNotificationManager.reset(); ShadowAlarmManager.reset();
    app=RuntimeEnvironment.getApplication(); nm=app.getSystemService(NotificationManager.class);
    shadowOf(nm).setNotificationPolicyAccessGranted(true); nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
    app.getSharedPreferences(ModeStore.PREF,0).edit().clear().commit();
    ModeManager.clock=()->clk[0]; ModeStateProvider.callerOverride=null;
    install(app.getPackageName(),"aa11"); install("kr.newniverse.launcher","aa11"); install("com.evil.app","bb22");
  }
  @After public void tearDown(){ ModeManager.clock=System::currentTimeMillis; ModeStateProvider.callerOverride=null; }

  @SuppressWarnings("deprecation")
  void install(String pkg,String sig){
    PackageInfo pi=new PackageInfo(); pi.packageName=pkg; pi.applicationInfo=new ApplicationInfo(); pi.applicationInfo.packageName=pkg;
    pi.signatures=new Signature[]{new Signature(sig)};
    shadowOf(app.getPackageManager()).installPackage(pi);
  }
  ActivityController<ModeShortcutActivity> go(String action,String caller,Intent extra){
    Intent i=new Intent(action).setClass(app,ModeShortcutActivity.class); if(extra!=null) i.putExtras(extra);
    ActivityController<ModeShortcutActivity> c=Robolectric.buildActivity(ModeShortcutActivity.class,i);
    if(caller!=null) shadowOf(c.get()).setCallingPackage(caller);
    c.create(); return c;
  }
  Intent meet(int timer){ return new Intent().putExtra("mode","meeting").putExtra("timer",timer).putExtra("exclusive",true); }
  Intent res(ActivityController<ModeShortcutActivity> c){ return shadowOf(c.get()).getResultIntent(); }

  @Test public void v5MeetingFeaturesStillThere() throws Exception {   // 대표님 규칙: 있던 것이 그대로 있는지
    assertTrue(ModeDefs.valid("meeting")); assertTrue(ModeDefs.timers("meeting")); assertFalse(ModeDefs.timers("drive"));
    assertArrayEquals(new int[]{30,60,120},ModeDefs.TIMERS);
    assertEquals("meeting",ModeDefs.fromSpeech("회의 시작")); assertEquals("meeting",ModeDefs.fromSpeech("회의 모드 켜"));
    JSONObject d=ModeStore.defaults("meeting"); assertEquals("none",d.optString("allow")); assertTrue(d.optBoolean("reply")); assertTrue(d.optString("text").contains("회의"));
    assertNotNull(ModeManager.class.getDeclaredMethods());
  }

  @Test public void launcherTimerSetsTheEndWithoutChangingThePhoneDefault() throws Exception {
    ModeStore.saveCfg(app,"meeting",new JSONObject().put("timer",120));
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(60));
    JSONObject a=ModeStore.active(app); assertNotNull(a); assertEquals("meeting",a.optString("id"));
    assertEquals(clk[0]+60*60000L,a.optLong("end"));
    assertEquals("전화 앱 설정의 기본 시간은 그대로",120,ModeStore.cfg(app,"meeting").optInt("timer"));
    Intent r=res(c); assertTrue(r.getBooleanExtra("ok",false)); assertEquals("meeting",r.getStringExtra("mode")); assertEquals(a.optLong("end"),r.getLongExtra("end",-1)); assertEquals(11,r.getIntExtra("ver",0));
    assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY,nm.getCurrentInterruptionFilter());
  }
  @Test public void timerZeroMeansUntilTurnedOff() throws Exception {
    ModeStore.saveCfg(app,"meeting",new JSONObject().put("timer",60));
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(0));
    assertEquals(0,ModeStore.active(app).optLong("end")); assertEquals(0,res(c).getLongExtra("end",-1)); assertEquals(60,ModeStore.cfg(app,"meeting").optInt("timer"));
  }
  @Test public void withoutTimerExtraThePhoneDefaultStillApplies() throws Exception {   // v5 동작 그대로
    ModeStore.saveCfg(app,"meeting",new JSONObject().put("timer",30));
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",new Intent().putExtra("mode","meeting"));
    assertEquals(clk[0]+30*60000L,ModeStore.active(app).optLong("end"));
  }
  @Test public void oddTimerValuesAreIgnoredNotTrusted() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(7));
    assertEquals("30/60/120 말고는 직접 끌 때까지",0,ModeStore.active(app).optLong("end"));
  }

  @Test public void extendAddsMinutesAndMovesTheAlarm() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(30));
    long e0=ModeStore.active(app).optLong("end");
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",30));
    assertEquals(e0+30*60000L,ModeStore.active(app).optLong("end")); assertEquals(e0+30*60000L,res(c).getLongExtra("end",-1)); assertTrue(res(c).getBooleanExtra("ok",false));
    ShadowAlarmManager.ScheduledAlarm al=shadowOf(app.getSystemService(AlarmManager.class)).peekNextScheduledAlarm(); assertNotNull(al); assertEquals(e0+30*60000L,al.triggerAtTime);
    clk[0]+=20*60000L; go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",60));
    assertEquals(e0+90*60000L,ModeStore.active(app).optLong("end"));
  }
  @Test public void extendOnUntilOffStartsFromNowAndIsCapped() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(0));
    go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",30));
    assertEquals(clk[0]+30*60000L,ModeStore.active(app).optLong("end"));
    for(int i=0;i<10;i++) go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",240));
    assertEquals("남은 시간은 12시간까지만",clk[0]+12L*3600000L,ModeStore.active(app).optLong("end"));
  }
  @Test public void extendWithNothingOnOrOnDriveDoesNothing() throws Exception {
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",30));
    assertFalse(res(c).getBooleanExtra("ok",true)); assertNull(ModeStore.active(app));
    ModeManager.start(app,"drive",0); go(ModeShortcutActivity.ACTION_EXTEND,"kr.newniverse.launcher",new Intent().putExtra("minutes",30));
    assertEquals(0,ModeStore.active(app).optLong("end"));
  }
  @Test public void strangersCannotExtend() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(30)); long e0=ModeStore.active(app).optLong("end");
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_EXTEND,"com.evil.app",new Intent().putExtra("minutes",60));
    assertEquals(e0,ModeStore.active(app).optLong("end")); assertEquals(Activity.RESULT_CANCELED,shadowOf(c.get()).getResultCode());
  }

  @Test public void exclusiveMeetingIsRefusedWhileDriveIsOnAndViceVersa() throws Exception {
    ModeManager.start(app,"drive",0);
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(30));
    assertEquals("drive",ModeStore.active(app).optString("id")); Intent r=res(c); assertFalse(r.getBooleanExtra("ok",true)); assertEquals("drive",r.getStringExtra("other"));
    ModeManager.stop(app,"manual"); ModeManager.start(app,"meeting",30);
    c=go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",new Intent().putExtra("mode","drive").putExtra("exclusive",true));
    assertEquals("meeting",ModeStore.active(app).optString("id")); assertEquals("meeting",res(c).getStringExtra("other"));
  }
  @Test public void withoutExclusiveItStillSwitchesLikeV5() throws Exception {
    ModeManager.start(app,"drive",0); go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",new Intent().putExtra("mode","meeting"));
    assertEquals("meeting",ModeStore.active(app).optString("id"));
  }
  @Test public void withoutDndAccessTheResultSaysSoAndNothingTurnsOn() throws Exception {
    shadowOf(nm).setNotificationPolicyAccessGranted(false);
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(60));
    assertNull(ModeStore.active(app)); Intent r=res(c); assertFalse(r.getBooleanExtra("ok",true)); assertEquals("dnd",r.getStringExtra("need"));
  }
  @Test public void turningOffReportsAndOpensTheSummary() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(60)); shadowOf(app).clearNextStartedActivities();
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_OFF,"kr.newniverse.launcher",null);
    assertNull(ModeStore.active(app)); assertNotNull(ModeStore.summary(app));
    Intent r=res(c); assertTrue(r.getBooleanExtra("ok",false)); assertTrue(r.getBooleanExtra("was",false)); assertEquals("meeting",r.getStringExtra("mode"));
    Intent next=shadowOf(app).getNextStartedActivity(); assertNotNull(next); assertEquals("summary",next.getStringExtra("view"));
    assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL,nm.getCurrentInterruptionFilter());
  }
  @Test public void turningOffWhenNothingIsOnDoesNotOpenSummary() throws Exception {
    shadowOf(app).clearNextStartedActivities();
    ActivityController<ModeShortcutActivity> c=go(ModeShortcutActivity.ACTION_OFF,"kr.newniverse.launcher",null);
    assertFalse(res(c).getBooleanExtra("was",true)); assertNull(shadowOf(app).getNextStartedActivity());
  }
  @Test public void calendarStartedMeetingNoLongerResetsThePhoneDefaultTimer() throws Exception {
    ModeStore.saveCfg(app,"meeting",new JSONObject().put("timer",60));
    ModeManager.start(app,"meeting",0,clk[0]+45*60000L);
    assertEquals(60,ModeStore.cfg(app,"meeting").optInt("timer"));
  }
  @Test public void autoEndStillWorks() throws Exception {
    go(ModeShortcutActivity.ACTION_ON,"kr.newniverse.launcher",meet(30));
    clk[0]+=31*60000L; ModeManager.tick(app); assertNull(ModeStore.active(app)); assertNotNull(ModeStore.summary(app));
  }

  // ---- 상태 창구 ----
  @Test public void stateProviderShowsModeToSameSignatureOnly() throws Exception {
    ModeManager.start(app,"meeting",0,clk[0]+30*60000L,false);
    Cursor ok=ModeStateProvider.build(app,true); assertTrue(ok.moveToFirst());
    assertEquals("meeting",ok.getString(ok.getColumnIndex("id"))); assertEquals(clk[0]+30*60000L,ok.getLong(ok.getColumnIndex("end"))); assertEquals(clk[0],ok.getLong(ok.getColumnIndex("now"))); assertEquals(11,ok.getInt(ok.getColumnIndex("ver")));
    assertEquals(0,ModeStateProvider.build(app,false).getCount());
  }
  @Test public void stateProviderWhenNothingIsOn() throws Exception {
    Cursor c=ModeStateProvider.build(app,true); assertTrue(c.moveToFirst()); assertEquals("",c.getString(0)); assertEquals(11,c.getInt(c.getColumnIndex("ver")));
  }
  @Test public void stateProviderThroughResolverChecksTheCaller() throws Exception {
    ProviderInfo pi=new ProviderInfo(); pi.authority=ModeStateProvider.AUTH; pi.name=ModeStateProvider.class.getName(); pi.packageName=app.getPackageName(); pi.exported=true;
    Robolectric.buildContentProvider(ModeStateProvider.class).create(pi);
    ModeManager.start(app,"drive",0);
    ModeStateProvider.callerOverride="kr.newniverse.launcher"; Cursor c=app.getContentResolver().query(ModeStateProvider.URI,null,null,null,null);
    assertNotNull(c); assertTrue(c.moveToFirst()); assertEquals("drive",c.getString(0)); c.close();
    ModeStateProvider.callerOverride="com.evil.app"; c=app.getContentResolver().query(ModeStateProvider.URI,null,null,null,null);
    assertEquals(0,c.getCount()); c.close();
    ModeStateProvider.callerOverride=null; c=app.getContentResolver().query(ModeStateProvider.URI,null,null,null,null); assertEquals("호출자를 알 수 없으면 거절",0,c==null?0:c.getCount());
  }
  @Test public void stateRowHasNoNumbersOrNames() throws Exception {
    Cursor c=ModeStateProvider.build(app,true); StringBuilder sb=new StringBuilder(); for(String n:c.getColumnNames()) sb.append(n).append(',');
    assertEquals("id,start,end,now,dnd,sent,ver,",sb.toString());
  }
  @Test public void manifestDeclaresTheStateWindowAndVersion() throws Exception {
    String m=new String(java.nio.file.Files.readAllBytes(new java.io.File("../../AndroidManifest.xml").toPath()),"UTF-8");
    int i=m.indexOf(".ModeStateProvider"); assertTrue(i>0); String tag=m.substring(m.lastIndexOf('<',i),m.indexOf("/>",i));
    assertTrue(tag.contains("kr.newniverse.phone.modestate")); assertTrue(tag.contains("android:exported=\"true\"")); assertFalse("쓰기 창구 아님",tag.contains("grantUriPermissions"));
    assertTrue("전화 앱 문은 그대로 있음",m.contains(".ModeShortcutActivity"));
    String b=new String(java.nio.file.Files.readAllBytes(new java.io.File("../../build.sh").toPath()),"UTF-8");
    assertTrue(b.contains("VC=11; VN=11-test"));
  }
}
