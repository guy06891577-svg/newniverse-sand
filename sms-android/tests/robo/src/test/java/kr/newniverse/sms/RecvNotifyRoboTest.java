package kr.newniverse.sms;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import static kr.newniverse.sms.RereadRoboTest.*;

import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.*;
import android.service.notification.StatusBarNotification;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

/** v15: 장문(LMS) 받기 → 알림이 ‘문자 알림’ 모양으로 뜨는지(런처 운전 모드가 알림으로 읽어 줌) + 알림 기록 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RecvNotifyRoboTest {
  static final String FROM = "01055556666";
  Application app;
  int seq = 0;

  @Before public void setUp() {
    SMS.clear(); MMS.clear(); PARTS.clear(); ADDR.clear(); QUERIES.clear(); SMS_INSERTS.clear(); MMS_FAIL = null; UPDATES.clear(); REJECT_EXTRA = false;
    app = RuntimeEnvironment.getApplication();
    shadowOf(app).grantPermissions(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS, android.Manifest.permission.POST_NOTIFICATIONS);
    ShadowContentResolver.registerProviderInternal("sms", Robolectric.buildContentProvider(SmsProv.class).create("sms").get());
    ShadowContentResolver.registerProviderInternal("mms", Robolectric.buildContentProvider(MmsProv.class).create("mms").get());
    app.getSharedPreferences("nv_diag", 0).edit().clear().commit();
    app.getSharedPreferences("nv_cal", 0).edit().clear().commit();
    MainActivity.viewing = ""; 
    ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll();
  }

  static String longKo() { StringBuilder b = new StringBuilder("[안동병원] 장준혁님 안녕하세요. 뉴니버스 장문 읽기 시험이에요.\n"); while (b.length() < 330) b.append("한글 장문이 도착하면 소리 내어 읽어 줘야 해요. "); return b.toString(); }

  void receive(String body, int charset, String key, String mid) throws Exception {
    Charset cs = charset == 38 ? Charset.forName("EUC-KR") : StandardCharsets.UTF_8;
    List<byte[]> ps = new ArrayList<>(); ps.add(MmsTest.smilPart());
    ps.add(MmsTest.part(MmsTest.ctGeneral(0x03, charset), MmsTest.concat(MmsTest.hdrCid("text_0"), MmsTest.hdrLoc("text_0.txt")), body.getBytes(cs)));
    byte[] pdu = MmsTest.retrieveConf("tr-" + mid, mid, FROM + "/TYPE=PLMN", 106, null, System.currentTimeMillis() / 1000L, ps);
    String name = key + "-1.pdu";
    java.io.File f = MmsFileProvider.file(app, name); f.getParentFile().mkdirs();
    try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) { os.write(pdu); }
    JSONObject o = new JSONObject(); o.put("loc", "http://mms/x"); o.put("tr", "tr-" + mid); o.put("sub", -1); o.put("at", System.currentTimeMillis()); o.put("tries", 1); o.put("from", FROM);
    MmsInbox.pend(app).edit().putString(key, o.toString()).commit();
    MmsInbox.onDownloaded(app, new Intent().putExtra("key", key).putExtra("file", name), android.app.Activity.RESULT_OK);
  }
  List<StatusBarNotification> msgNotifs() {
    List<StatusBarNotification> L = new ArrayList<>();
    for (StatusBarNotification s : ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).getActiveNotifications())
      if (Notification.CATEGORY_MESSAGE.equals(s.getNotification().category)) L.add(s);
    return L;
  }
  Map<String,?> diag() { return app.getSharedPreferences("nv_diag", 0).getAll(); }

  @Test public void lms_utf8_postsMessageNotificationWithWholeText() throws Exception {
    String body = longKo();
    receive(body, 106, "k1", "m1");
    assertEquals("저장됨", 1, MMS.size());
    List<StatusBarNotification> L = msgNotifs();
    assertEquals("문자 알림 한 개", 1, L.size());
    Notification n = L.get(0).getNotification();
    assertEquals(app.getPackageName(), L.get(0).getPackageName());
    assertEquals(body.trim(), String.valueOf(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)));
    assertEquals(body.trim(), String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TEXT)));
    assertEquals("010-5555-6666", n.extras.getString(Notification.EXTRA_TITLE));
  }

  @Test public void lms_eucKr_isDecodedInNotification() throws Exception {
    String body = longKo();
    receive(body, 38, "k2", "m2");
    List<StatusBarNotification> L = msgNotifs();
    assertEquals(1, L.size());
    assertEquals(body.trim(), String.valueOf(L.get(0).getNotification().extras.getCharSequence(Notification.EXTRA_BIG_TEXT)));
  }

  @Test public void lms_receivedTwice_secondIsStillNotified() throws Exception {
    receive(longKo(), 106, "k3", "m3");
    ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll();
    receive(longKo() + "둘째", 106, "k4", "m4"); // 같은 사람이 또 보냄(다른 장문)
    assertEquals(1, msgNotifs().size());
  }

  @Test public void lms_alreadyStoredBySystem_stillNotifiesOnce() throws Exception {
    // 시스템(또는 이전 시도)이 같은 장문을 이미 저장해 둔 경우: 예전에는 알림이 아예 안 떴음
    MMS.add(row("_id", 50L, "msg_box", 1, "date", System.currentTimeMillis() / 1000L, "m_id", "m5", "tr_id", "tr-m5", "m_type", 132));
    receive(longKo(), 106, "k5", "m5");
    assertEquals("이미 저장돼 있어도 우리가 아직 알린 적 없으면 알림", 1, msgNotifs().size());
    ((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).cancelAll();
    receive(longKo(), 106, "k5b", "m5"); // 같은 장문을 또 받음 → 두 번 알리지 않음
    assertEquals(0, msgNotifs().size());
    assertEquals("dup", diag().get("mn_why"));
  }

  @Test public void lms_whileViewingThatConversation_skipsNotification_andSaysWhy() throws Exception {
    MainActivity.viewing = FROM; MainActivity.resumed = true;
    try { receive(longKo(), 106, "k6", "m6"); } finally { MainActivity.resumed = false; MainActivity.viewing = ""; }
    assertEquals(0, msgNotifs().size());
    assertEquals("viewing", diag().get("mn_why"));
  }

  @Test public void lms_notification_diagnostics_noBodyNoNumber() throws Exception {
    String body = longKo();
    receive(body, 106, "k7", "m7");
    assertEquals("posted", diag().get("mn_why"));
    assertEquals(body.trim().length(), ((Number) diag().get("mn_len")).intValue());
    assertEquals("MMS", diag().get("mn_src"));
    String all = diag().toString() + SmsDiag.json(app).toString();
    assertFalse(all.contains("장준혁") || all.contains("5555") || all.contains("한글 장문이"));
    JSONObject j = SmsDiag.json(app);
    assertEquals("posted", j.getString("mnWhy"));
    assertTrue(j.getLong("mnAt") > 0);
  }

  @Test public void lms_notificationsBlocked_isRecorded() throws Exception {
    shadowOf((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).setNotificationsEnabled(false);
    receive(longKo(), 106, "k8", "m8");
    assertEquals("blocked", diag().get("mn_why"));
    shadowOf((NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE)).setNotificationsEnabled(true);
  }

  @Test public void sms_notification_alsoRecorded() throws Exception {
    SmsInbox.notify(app, FROM, "짧은 문자예요", true, "SMS");
    assertEquals(1, msgNotifs().size());
    assertEquals("SMS", diag().get("mn_src"));
    assertEquals("posted", diag().get("mn_why"));
  }
}
