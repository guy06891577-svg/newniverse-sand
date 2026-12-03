package kr.newniverse.launcher;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

/** v56 회의 모드: 전화 앱 문을 부르는 인텐트·버전 확인·상태 읽기·결과 풀기 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class MeetingLinkTest {
  public static class Fake extends ContentProvider {
    static volatile Object[] row=null; static volatile boolean boom=false;
    @Override public boolean onCreate(){ return true; }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){
      if(boom) throw new SecurityException("x");
      MatrixCursor m=new MatrixCursor(new String[]{"id","start","end","now","dnd","sent","ver"}); if(row!=null) m.addRow(row); return m; }
    @Override public String getType(Uri u){ return null; } @Override public Uri insert(Uri u,ContentValues v){ return null; }
    @Override public int delete(Uri u,String s,String[] a){ return 0; } @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
  }
  Context app;
  @Before public void up(){ app=RuntimeEnvironment.getApplication(); Fake.row=null; Fake.boom=false; }
  @SuppressWarnings("deprecation")
  void phone(int vc){
    PackageInfo pi=new PackageInfo(); pi.packageName=MeetingLink.PHONE; pi.versionName=vc+"-test"; pi.versionCode=vc; pi.applicationInfo=new ApplicationInfo(); pi.applicationInfo.packageName=MeetingLink.PHONE;
    shadowOf(app.getPackageManager()).installPackage(pi);
  }
  void provider(){ ProviderInfo i=new ProviderInfo(); i.authority=MeetingLink.PHONE+".modestate"; i.name=Fake.class.getName(); i.packageName=app.getPackageName(); i.exported=true; Robolectric.buildContentProvider(Fake.class).create(i); }

  @Test public void phoneStatusNoneOldOk(){
    assertEquals("none",MeetingLink.phoneStatus(app));
    phone(10); assertEquals("v10 은 옛 버전 안내","old",MeetingLink.phoneStatus(app));
    phone(11); assertEquals("ok",MeetingLink.phoneStatus(app));
    phone(12); assertEquals("ok",MeetingLink.phoneStatus(app));
  }
  @Test public void intentsGoToThePhoneAppDoorExplicitly(){
    Intent on=MeetingLink.intent("on",60);
    assertEquals("kr.newniverse.phone.MODE_ON",on.getAction()); assertEquals("kr.newniverse.phone",on.getComponent().getPackageName()); assertEquals("kr.newniverse.phone.ModeShortcutActivity",on.getComponent().getClassName());
    assertEquals("meeting",on.getStringExtra("mode")); assertEquals(60,on.getIntExtra("timer",-1)); assertTrue(on.getBooleanExtra("exclusive",false));
    assertEquals(0,MeetingLink.intent("on",0).getIntExtra("timer",-1));
    Intent off=MeetingLink.intent("off",0); assertEquals("kr.newniverse.phone.MODE_OFF",off.getAction()); assertEquals("meeting",off.getStringExtra("mode"));
    Intent ex=MeetingLink.intent("extend",30); assertEquals("kr.newniverse.phone.MODE_EXTEND",ex.getAction()); assertEquals(30,ex.getIntExtra("minutes",0));
    for(Intent i:new Intent[]{on,off,ex}){ assertNull("암시적 인텐트 아님",i.getData()); assertNotNull(i.getComponent()); }
  }
  @Test public void stateWithoutPhoneOrOldPhoneNeverTouchesTheProvider() throws Exception {
    JSONObject o=new JSONObject(MeetingLink.state(app)); assertEquals("none",o.getString("phone")); assertFalse(o.getBoolean("api"));
    phone(10); provider(); Fake.row=new Object[]{"meeting",1L,2L,3L,1,0,11};
    o=new JSONObject(MeetingLink.state(app)); assertEquals("old",o.getString("phone")); assertFalse(o.getBoolean("api")); assertEquals("",o.getString("id"));
  }
  @Test public void stateReadsMeetingFromPhone() throws Exception {
    phone(11); provider(); Fake.row=new Object[]{"meeting",1000L,5000L,2000L,1,2,11};
    JSONObject o=new JSONObject(MeetingLink.state(app));
    assertEquals("ok",o.getString("phone")); assertTrue(o.getBoolean("api")); assertEquals("meeting",o.getString("id")); assertEquals(1000L,o.getLong("start")); assertEquals(5000L,o.getLong("end")); assertEquals(2000L,o.getLong("now")); assertTrue(o.getBoolean("dnd")); assertEquals(2,o.getInt("sent"));
  }
  @Test public void stateNothingOnOrDriveOn() throws Exception {
    phone(11); provider(); Fake.row=new Object[]{"",0L,0L,9L,0,0,11};
    assertEquals("",new JSONObject(MeetingLink.state(app)).getString("id"));
    Fake.row=new Object[]{"drive",1L,0L,9L,1,0,11}; assertEquals("drive",new JSONObject(MeetingLink.state(app)).getString("id"));
  }
  @Test public void providerRefusingOrEmptyIsHandledNotCrashing() throws Exception {
    phone(11); provider(); Fake.row=null;
    JSONObject o=new JSONObject(MeetingLink.state(app)); assertFalse("줄이 없으면(서명이 다름) 창구 닫힘",o.getBoolean("api"));
    Fake.boom=true; o=new JSONObject(MeetingLink.state(app)); assertFalse(o.getBoolean("api")); assertEquals("",o.getString("id"));
  }
  @Test public void resultFromNewPhone() throws Exception {
    Intent d=new Intent().putExtra("ok",true).putExtra("mode","meeting").putExtra("end",777L).putExtra("was",true);
    JSONObject o=new JSONObject(MeetingLink.result("on",Activity.RESULT_OK,d));
    assertEquals("on",o.getString("act")); assertTrue(o.getBoolean("got")); assertTrue(o.getBoolean("ok")); assertEquals(777L,o.getLong("end")); assertEquals("",o.getString("need"));
    d=new Intent().putExtra("ok",false).putExtra("need","dnd"); o=new JSONObject(MeetingLink.result("on",Activity.RESULT_OK,d)); assertFalse(o.getBoolean("ok")); assertEquals("dnd",o.getString("need"));
    d=new Intent().putExtra("ok",false).putExtra("other","drive"); o=new JSONObject(MeetingLink.result("on",Activity.RESULT_OK,d)); assertEquals("drive",o.getString("other"));
  }
  @Test public void resultCanceledOrMissingIsNotOk() throws Exception {
    JSONObject o=new JSONObject(MeetingLink.result("on",Activity.RESULT_CANCELED,null)); assertFalse(o.getBoolean("ok")); assertFalse(o.getBoolean("got"));
    o=new JSONObject(MeetingLink.result("off",Activity.RESULT_CANCELED,new Intent().putExtra("ok",true))); assertFalse("취소되면 결과를 믿지 않음",o.getBoolean("ok"));
  }
  @Test public void nothingInTheLauncherSendsSmsOrTouchesDnd() throws Exception {
    String src=new String(java.nio.file.Files.readAllBytes(new java.io.File("../../src/kr/newniverse/launcher/MeetingLink.java").toPath()),"UTF-8");
    for(String bad:new String[]{"SmsManager","setInterruptionFilter","NotificationManager","SEND_SMS","INTERNET"}) assertFalse(bad,src.contains(bad));
  }
}
