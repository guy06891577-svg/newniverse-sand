package kr.newniverse.launcher;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.app.Notification;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** v59: 운전 모드 문자 읽기 길이 — 400자까지 끝까지, 넘으면 문장 끝에서 끊고 「이하 생략, 나머지는 화면에서 보세요」. 엔진 한도를 넘으면 나눠 이어 읽기 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DriveReadLenTest {
  static final String OMIT = "이하 생략, 나머지는 화면에서 보세요";
  Application app; NotifService svc; List<String> spoken; List<Integer> queues; List<String> ids;

  @Before public void setUp() {
    DriveReader.queue.clear(); DriveReader.busy = false; DriveReader.tts = null; DriveReader.seen.clear();
    app = RuntimeEnvironment.getApplication();
    spoken = new ArrayList<>(); queues = new ArrayList<>(); ids = new ArrayList<>();
    DriveReader.testMaker = (c, l, e) -> {
      new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> l.onInit(TextToSpeech.SUCCESS));
      return new NvTts.Eng() {
        UtteranceProgressListener lis;
        public void setAudioAttributes(android.media.AudioAttributes a) {}
        public int setLanguage(Locale loc) { return TextToSpeech.LANG_AVAILABLE; }
        public void setOnUtteranceProgressListener(UtteranceProgressListener l) { lis = l; }
        public int speak(String t, int q, Bundle p, String id) { spoken.add(t); queues.add(q); ids.add(id);
          final UtteranceProgressListener L = lis; if (L != null) { L.onStart(id); new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> L.onDone(id), 50); }
          return TextToSpeech.SUCCESS; }
        public int setSpeechRate(float r) { return TextToSpeech.SUCCESS; }
        public void stop() {} public void shutdown() {} };
    };
    svc = Robolectric.setupService(NotifService.class);
    DriveReader.set(app, true);
  }
  @After public void tearDown() { DriveReader.set(app, false); DriveReader.testMaker = null; DriveReader.tts = null; NvTts.testMaxLen = 0; }

  void idle() { for (int i = 0; i < 12; i++) ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(200)); }
  static int id = 100;
  StatusBarNotification sbn(Notification n) { return new StatusBarNotification("kr.newniverse.sms", "kr.newniverse.sms", id++, null, Process.myUid(), 0, n, Process.myUserHandle(), null, 1000 + id); }
  Notification big(String title, String text) {
    return new Notification.Builder(app, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(text)
        .setStyle(new Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_MESSAGE).build();
  }
  static String rep(String unit, int minLen) { StringBuilder b = new StringBuilder(); while (b.length() < minLen) b.append(unit); return b.toString(); }
  /** 문장 단위로 이어 붙여 길이가 정확히 n 이 되게(마지막은 잘라서 공백으로 끝남) */
  static String sentenceBlock(int n) { String u = "오늘 회의는 오후 세 시에 시작합니다. "; StringBuilder b = new StringBuilder(); while (b.length() < n) b.append(u); return b.substring(0, n); }

  @Test public void shortText_readFully() {
    assertEquals("다음주 목요일 2시에 안동대학교서 봐", DriveReader.readText("다음주 목요일 2시에 안동대학교서 봐"));
  }

  @Test public void between160and400_readFully_noOmit() {
    String t = sentenceBlock(300);
    assertEquals(300, t.length());
    String r = DriveReader.readText(t);
    assertFalse(r.contains("이하 생략"));
    assertEquals(t.trim(), r);
  }

  @Test public void exactly400_readFully() {
    String t = sentenceBlock(400);
    assertFalse(DriveReader.readText(t).contains("이하 생략"));
  }

  @Test public void over400_withSentenceEnds_cutsAtLastSentenceEndWithin400() {
    // 문장 40자씩: 390자 지점에 문장 끝이 오도록
    String u = "가나다라마바사아자차카타파하 가나다라마바사아자차. ";   // 길이 확인
    StringBuilder b = new StringBuilder(); while (b.length() < 700) b.append(u);
    String t = b.toString();
    String r = DriveReader.readText(t);
    assertTrue(r.endsWith(". " + OMIT) || r.endsWith(OMIT));
    String head = r.substring(0, r.length() - OMIT.length()).trim();
    assertTrue("끊긴 곳은 문장 끝", head.endsWith("."));
    assertTrue("400자 안쪽", head.length() <= 400);
    assertTrue("원문의 앞부분", t.startsWith(head));
    // 다음 문장 끝까지 넣으면 400자를 넘어야 함(= 가능한 가장 뒤의 문장 끝)
    int nextEnd = t.indexOf(". ", head.length() - 1 + 2) + 1;
    assertTrue(nextEnd > 400);
  }

  @Test public void over400_yoDaSpace_isSentenceEnd() {
    String u = "내일 학교에서 봐요 그리고 준비물도 챙겨 와요 알겠지요 ";   // 마침표 없이 「요 」
    String t = rep(u, 650);
    String r = DriveReader.readText(t);
    assertTrue(r, r.endsWith(OMIT));
    String head = r.substring(0, r.length() - OMIT.length()).trim();
    assertTrue(head, head.endsWith("요.") || head.endsWith("요"));
    assertTrue(head.length() <= 402);
  }

  @Test public void over400_newline_isSentenceEnd() {
    String line = "첫째 줄 내용입니다 여기에 조금 더 길게 적어요";
    StringBuilder b = new StringBuilder(); while (b.length() < 650) b.append(line).append('\n');
    String r = DriveReader.readText(b.toString());
    String head = r.substring(0, r.length() - OMIT.length()).trim();
    assertTrue(head, head.endsWith("입니다."));   // 「입니다 」(다 뒤 공백)도 문장 끝 — 줄 중간의 자연스러운 끊김
    assertFalse(head.contains("\n"));
  }

  @Test public void over400_noSentenceEnd_cutsAtLastSpace_notMidWord() {
    StringBuilder b = new StringBuilder(); while (b.length() < 700) b.append("가나다라마바사 ");   // 마침표 없음, 공백만
    String t = b.toString();
    String r = DriveReader.readText(t);
    String head = r.substring(0, r.length() - OMIT.length()).trim();
    assertTrue(head.endsWith("가나다라마바사."));
    assertTrue(head.length() <= 402);
    // 단어가 잘리지 않았는지: 공백으로 나눈 조각이 모두 원래 단어
    for (String w : head.replace(".", "").split(" ")) assertEquals("가나다라마바사", w);
  }

  @Test public void over400_noSpacesAtAll_stillFinite() {
    String t = rep("가", 600);
    String r = DriveReader.readText(t);
    assertTrue(r.endsWith(OMIT));
    assertTrue(r.length() <= 400 + OMIT.length() + 2);
  }

  @Test public void emoji_notSplit_andUrlDotsNotSentenceEnd() {
    StringBuilder b = new StringBuilder();
    while (b.length() < 395) b.append("사진 링크 https://example.com/abc 확인 ");
    b.append("😀😀😀");
    while (b.length() < 700) b.append(" 그리고 더 이어지는 내용");
    String t = b.toString();
    // 400 경계가 이모지 서로게이트 쌍 안이 되도록 조정
    String r = DriveReader.readText(t);
    for (int i = 0; i < r.length(); i++) {
      char c = r.charAt(i);
      if (Character.isHighSurrogate(c)) assertTrue(i + 1 < r.length() && Character.isLowSurrogate(r.charAt(i + 1)));
      if (Character.isLowSurrogate(c)) assertTrue(i > 0 && Character.isHighSurrogate(r.charAt(i - 1)));
    }
    String head = r.substring(0, r.length() - OMIT.length()).trim();
    assertFalse("URL 중간의 점에서 끊지 않음", head.endsWith("example.") || head.endsWith("https:"));
  }

  @Test public void decimalPoint_notSentenceEnd() {
    StringBuilder b = new StringBuilder("속도는 3.5 정도 ");
    while (b.length() < 700) b.append("그리고 계속 이어지는 말 ");
    String r = DriveReader.readText(b.toString());
    assertTrue(r.startsWith("속도는 3.5 정도"));
    assertFalse(r.contains("3. 이하"));
  }

  // ---- 실제 경로: 알림 → DriveReader → TTS ----
  @Test public void notification_longLms_over160_under400_isReadFully() {
    String body = sentenceBlock(330);
    svc.onNotificationPosted(sbn(big("엄마", body)));
    idle();
    assertEquals(1, spoken.size());
    assertTrue(spoken.get(0).startsWith("엄마님 문자. "));
    assertTrue("160자에서 안 잘림", spoken.get(0).contains(body.trim()));
    assertFalse(spoken.get(0).contains("이하 생략"));
  }

  @Test public void notification_veryLong_getsOmitPhrase() {
    String body = sentenceBlock(900);
    svc.onNotificationPosted(sbn(big("엄마", body)));
    idle();
    assertEquals(1, spoken.size());
    assertTrue(spoken.get(0).endsWith(OMIT));
  }

  @Test public void notification_newlinePreservedForBoundary() {
    StringBuilder b = new StringBuilder(); for (int i = 0; i < 30; i++) b.append("줄 번호 ").append(i).append(" 내용이 조금 길게 이어져요\n");
    Notification n = new Notification.Builder(app, "c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("엄마")
        .setStyle(new Notification.BigTextStyle().bigText(b.toString())).setCategory(Notification.CATEGORY_MESSAGE).build();
    String[] w = DriveReader.extract(n);
    assertTrue("줄바꿈이 남아 있어야 문장 끝으로 씀", w[1].contains("\n"));
  }

  @Test public void msgPeek_forWebFallback_usesSameRule() {
    String body = sentenceBlock(900);
    svc.onListenerConnected();
    android.app.NotificationManager nm = app.getSystemService(android.app.NotificationManager.class);
    nm.notify(4242, big("엄마", body));
    shadowOf(svc).addActiveNotification(sbn(big("엄마", body)));
    String j = NotifService.msgPeek();
    assertTrue(j.contains(OMIT));
  }

  // ---- 엔진 한도 초과 → 나눠 이어 읽기 ----
  @Test public void engineLimit_splitsAndContinues_doneOnlyAfterLast() {
    NvTts.testMaxLen = 120;
    String body = sentenceBlock(390);
    svc.onNotificationPosted(sbn(big("엄마", body)));
    idle();
    assertTrue("여러 조각: " + spoken.size(), spoken.size() >= 3);
    assertEquals(TextToSpeech.QUEUE_FLUSH, (int) queues.get(0));
    for (int i = 1; i < queues.size(); i++) assertEquals(TextToSpeech.QUEUE_ADD, (int) queues.get(i));
    String joined = String.join(" ", spoken).replaceAll("\\s+", " ");
    assertTrue(joined.contains("엄마님 문자."));
    for (String p : spoken) assertTrue(p.length() <= 120);
    // 원문 전체가 들어 있는지(공백 정리 후)
    String all = joined.replace(" ", "");
    String want = ("엄마님 문자. " + body).replace(" ", "");
    assertEquals("조각을 이으면 원래 글 전체", want, all);
    assertFalse("끝났으면 다음 문자 처리 가능", DriveReader.busy);
  }

  @Test public void engineLimit_default4000_singleUtterance() {
    String body = sentenceBlock(390);
    svc.onNotificationPosted(sbn(big("엄마", body)));
    idle();
    assertEquals(1, spoken.size());
  }

  @Test public void splitForEngine_unit() {
    List<String> p = NvTts.splitForEngine("하나 둘 셋. 넷 다섯 여섯. 일곱 여덟 아홉.", 12);
    assertTrue(p.size() >= 3);
    for (String x : p) assertTrue(x, x.length() <= 12);
    assertEquals("하나 둘 셋. 넷 다섯 여섯. 일곱 여덟 아홉.", String.join(" ", p));
  }
}
