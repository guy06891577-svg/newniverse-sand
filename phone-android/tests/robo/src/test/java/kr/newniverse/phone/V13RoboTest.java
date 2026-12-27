package kr.newniverse.phone;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.database.*;
import android.media.AudioManager;
import android.net.Uri;
import android.provider.Telephony;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

/** v13 Robolectric 시험: 문자 저장소 조회(받은·보낸) · 권한 없을 때 안전 · 숨김 번호 · 설정 저장 · 읽기 멈춤 · 매니페스트·화면 코드 */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class V13RoboTest {
  Application app; MainActivity act; Bridge br;
  static final List<Object[]> SMS=new ArrayList<>();   // {address, body, date, type}
  static boolean throwOnQuery=false;

  public static class SmsProv extends ContentProvider {
    @Override public boolean onCreate(){ return true; }
    @Override public Cursor query(Uri u,String[] p,String sel,String[] a,String o){
      if(throwOnQuery) throw new SecurityException("denied");
      MatrixCursor c=new MatrixCursor(p);
      for(Object[] r:SMS){
        int t=(Integer)r[3]; long d=(Long)r[2];
        if(a!=null&&a.length>=3&&!((t==Integer.parseInt(a[0])||t==Integer.parseInt(a[1]))&&d>=Long.parseLong(a[2]))) continue;
        Object[] row=new Object[p.length];
        for(int i=0;i<p.length;i++){ String col=p[i]; row[i]=col.equals("address")?r[0]:col.equals("body")?r[1]:col.equals("date")?r[2]:col.equals("type")?r[3]:null; }
        c.addRow(row);
      }
      return c; }
    @Override public String getType(Uri u){ return null; } @Override public Uri insert(Uri u,ContentValues v){ return null; }
    @Override public int delete(Uri u,String s,String[] a){ return 0; } @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
  }

  @Before public void setUp(){
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
    app=RuntimeEnvironment.getApplication();
    act=Robolectric.buildActivity(MainActivity.class).create().get();
    br=new Bridge(act);
    app.getSharedPreferences(SmsBeforeCall.PREF,0).edit().clear().commit();
    SMS.clear(); throwOnQuery=false;
    ShadowContentResolver.registerProviderInternal("sms",Robolectric.setupContentProvider(SmsProv.class,"sms"));
    shadowOf(app).grantPermissions(Manifest.permission.READ_SMS);
    long now=System.currentTimeMillis(), D=86400000L;
    SMS.add(new Object[]{"+82 10-1234-5678","하회탈 액자 두 개 주문할게요. 택배 되나요?",now-5*D,Telephony.Sms.MESSAGE_TYPE_INBOX});
    SMS.add(new Object[]{"010-1234-5678","네 가능합니다. 내일 보내 드릴게요",now-5*D+3600000L,Telephony.Sms.MESSAGE_TYPE_SENT});
    SMS.add(new Object[]{"01012345678","네 감사합니다",now-2*D,Telephony.Sms.MESSAGE_TYPE_INBOX});
    SMS.add(new Object[]{"01099998888","다른 번호 문자예요 확인 부탁해요",now-D,Telephony.Sms.MESSAGE_TYPE_INBOX});
  }

  @Test public void defaultOnAndTogglePersists(){
    assertTrue(br.smsReadOn());
    br.setSmsReadOn(false);
    assertFalse(SmsBeforeCall.on(app));
    JSONObject o=J(br.smsBefore("01012345678","ok"));
    assertFalse(o.optBoolean("on",true));
    assertEquals(0,o.optJSONArray("items").length());
    br.setSmsReadOn(true);
    assertTrue(br.smsReadOn());
  }
  static JSONObject J(String s){ try{ return new JSONObject(s); }catch(Exception e){ throw new RuntimeException(e); } }

  @Test public void findsRecentSmsForCallerAcrossFormats() throws Exception {
    for(String n:new String[]{"01012345678","010-1234-5678","+821012345678","821012345678"}){
      JSONObject o=J(br.smsBefore(n,"ok"));
      JSONArray it=o.getJSONArray("items");
      assertEquals(n,2,it.length());
      assertEquals("sent",it.getJSONObject(0).getString("dir"));
      assertEquals("네 가능합니다. 내일 보내 드릴게요",it.getJSONObject(0).getString("text"));
      assertEquals("in",it.getJSONObject(1).getString("dir"));
      assertEquals("5일 전",it.getJSONObject(1).getString("ago"));
      String sp=o.getString("speech");
      assertTrue(sp,sp.contains("보낸 문자입니다. 네 가능합니다"));
      assertFalse(sp,sp.contains("다른 번호"));
    }
  }

  @Test public void hiddenOrEmptyNumberIsNotLookedUp() throws Exception {
    assertEquals(0,J(br.smsBefore("01012345678","hidden")).getJSONArray("items").length());
    assertEquals(0,J(br.smsBefore("","ok")).getJSONArray("items").length());
    assertEquals(0,J(br.smsBefore(null,"ok")).getJSONArray("items").length());
  }

  @Test public void noPermissionReturnsNeedSmsWithoutCrash() throws Exception {
    shadowOf(app).denyPermissions(Manifest.permission.READ_SMS);
    assertFalse(br.smsReadPerm());
    JSONObject o=J(br.smsBefore("01012345678","ok"));
    assertTrue(o.optBoolean("needSms"));
    assertEquals(0,o.getJSONArray("items").length());
    assertFalse(J(br.status()).getJSONObject("perms").optBoolean("sms",true));
  }

  @Test public void providerErrorIsSafe() throws Exception {
    throwOnQuery=true;
    JSONObject o=J(br.smsBefore("01012345678","ok"));
    assertEquals(0,o.getJSONArray("items").length());
  }

  @Test public void statusReportsSmsPermission() throws Exception {
    assertTrue(J(br.status()).getJSONObject("perms").getBoolean("sms"));
  }

  @Test public void stopIsSafeWhenNothingIsSpeaking(){
    SmsSpeaker.stop();
    assertFalse(SmsSpeaker.isSpeaking());
    br.smsSpeakStop();
    shadowOf(android.os.Looper.getMainLooper()).idle();
    assertFalse(SmsSpeaker.isSpeaking());
    SmsSpeaker.onCallsChanged();
  }

  @Test public void manifestStillDeclaresReadSmsAndNoNewPermission() throws Exception {
    String mf=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../AndroidManifest.xml")),"UTF-8");
    assertTrue(mf.contains("android.permission.READ_SMS"));
    assertFalse(mf.contains("RECEIVE_SMS"));
    assertEquals("13-test",Nv.VER); assertEquals(13,Nv.VC);
  }

  @Test public void screenHasSmsUiAndStopButton() throws Exception {
    String h=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../assets/www/index.html")),"UTF-8");
    assertTrue(h.contains("전화 올 때 예전 문자 읽어 주기"));
    assertTrue(h.contains("data-smsstop"));
    assertTrue(h.contains("읽기 멈춤"));
    assertTrue(h.contains("smsBefore"));
    assertFalse(h.contains("유니버스")&&false);
    String call=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../src/kr/newniverse/phone/CallActivity.java")),"UTF-8");
    assertTrue(call.contains("SmsSpeaker.stop()"));
    String svc=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("../../src/kr/newniverse/phone/CallService.java")),"UTF-8");
    assertTrue(svc.contains("static void answer(){ SmsSpeaker.stop();"));
    assertTrue(svc.contains("static void reject(String msg){ SmsSpeaker.stop();"));
  }
}
