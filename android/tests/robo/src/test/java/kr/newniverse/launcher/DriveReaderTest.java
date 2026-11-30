package kr.newniverse.launcher;

import android.app.Application;
import android.app.Notification;
import android.app.Person;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.media.AudioAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** v49: 알림 서비스 onNotificationPosted → DriveReader → NvTts.speak 실제 경로(흉내 없이 서비스 메서드를 직접 부름) */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class DriveReaderTest {
  Application app; NotifService svc; List<String> spoken; List<Integer> inits; List<Integer> usages; List<Bundle> params;

  @Before public void setUp(){
    DriveReader.queue.clear(); DriveReader.busy=false;
    app=RuntimeEnvironment.getApplication();
    spoken=new ArrayList<>(); inits=new ArrayList<>(); usages=new ArrayList<>(); params=new ArrayList<>();
    DriveReader.tts=null; DriveReader.seen.clear();
    DriveReader.testMaker=(c,l,e)->{
      inits.add(1);
      // 초기화 완료는 나중에(메인 루퍼) — 그 전에 부른 speak는 기다렸다가 한 번만 읽어야 함
      new android.os.Handler(android.os.Looper.getMainLooper()).post(()->l.onInit(TextToSpeech.SUCCESS));
      return new NvTts.Eng(){
        UtteranceProgressListener lis;
        public void setAudioAttributes(AudioAttributes a){ usages.add(a.getUsage()); }
        public int setLanguage(Locale loc){ return TextToSpeech.LANG_AVAILABLE; }
        public void setOnUtteranceProgressListener(UtteranceProgressListener l){ lis=l; }
        public int speak(String t,int q,Bundle p,String id){ spoken.add(t); params.add(p); final UtteranceProgressListener L=lis; if(L!=null){ L.onStart(id); new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->L.onDone(id),50); } return TextToSpeech.SUCCESS; }
        public int setSpeechRate(float r){ return TextToSpeech.SUCCESS; }
        public void stop(){} public void shutdown(){} };
    };
    android.media.AudioManager am=(android.media.AudioManager)app.getSystemService(android.content.Context.AUDIO_SERVICE);
    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)/2,0);
    svc=Robolectric.setupService(NotifService.class);
    DriveReader.set(app,true);
  }
  @After public void tearDown(){ DriveReader.set(app,false); DriveReader.testMaker=null; DriveReader.tts=null; }

  void idle(){ for(int i=0;i<6;i++){ ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(200)); } }
  static int id=1;
  StatusBarNotification sbn(String pkg,Notification n,long at){
    return new StatusBarNotification(pkg,pkg,id++,null,Process.myUid(),0,n,Process.myUserHandle(),null,at);
  }
  Notification plain(String title,String text,String cat){
    Notification.Builder b=new Notification.Builder(app,"c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(text);
    if(cat!=null) b.setCategory(cat);
    return b.build();
  }

  @Test public void samsungMessagesIsReadAfterTtsInit(){
    svc.onNotificationPosted(sbn("com.samsung.android.messaging",plain("엄마","언제 와",null),1000));
    assertTrue("초기화 전에는 아직 안 읽음", spoken.isEmpty());
    idle();
    assertEquals(1,spoken.size());
    assertEquals("엄마님 문자. 언제 와",spoken.get(0));
  }

  @Test public void kakaoMessagingStyleLastMessage(){
    Person me=new Person.Builder().setName("나").build(), kim=new Person.Builder().setName("김민수").build();
    Notification n=new Notification.Builder(app,"c").setSmallIcon(android.R.drawable.ic_dialog_info)
      .setStyle(new Notification.MessagingStyle(me).addMessage("첫 메시지",1,kim).addMessage("지금 출발해",2,kim))
      .setContentTitle("김민수").setContentText("2개의 새 메시지").build();
    svc.onNotificationPosted(sbn("com.kakao.talk",n,2000)); idle();
    assertEquals("카카오톡. 김민수님 문자. 지금 출발해",spoken.get(0));
  }

  @Test public void newniverseAndGoogleMessagesAndBigText(){
    Notification n=new Notification.Builder(app,"c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("아빠").setContentText("짧은")
      .setStyle(new Notification.BigTextStyle().bigText("긴 본문입니다")).build();
    svc.onNotificationPosted(sbn("kr.newniverse.sms",n,3000));
    svc.onNotificationPosted(sbn("com.google.android.apps.messaging",plain("회사","회의 3시",null),3001));
    idle();
    assertEquals("두 문자 모두 차례로(엔진 준비 중에 와도 빠짐없이)",2,spoken.size());
    assertEquals("아빠님 문자. 긴 본문입니다",spoken.get(0));
    assertEquals("회사님 문자. 회의 3시",spoken.get(1));
  }

  @Test public void notReadWhenDriveOffOrNotMessage(){
    DriveReader.set(app,false);
    svc.onNotificationPosted(sbn("com.samsung.android.messaging",plain("엄마","언제 와",null),4000));
    DriveReader.set(app,true);
    svc.onNotificationPosted(sbn("com.coupang.mobile",plain("쿠팡","특가",null),4001));
    idle();
    assertTrue(spoken.isEmpty());
  }

  @Test public void otherAppWithMessageCategoryIsRead(){
    svc.onNotificationPosted(sbn("org.telegram.messenger",plain("친구","안녕",Notification.CATEGORY_MESSAGE),4100)); idle();
    assertEquals("친구님 문자. 안녕",spoken.get(0));
  }

  @Test public void sameNotificationRepostedIsReadOnce(){
    StatusBarNotification s=sbn("com.samsung.android.messaging",plain("엄마","언제 와",null),5000);
    svc.onNotificationPosted(s); svc.onNotificationPosted(s);
    svc.onNotificationPosted(sbn("com.samsung.android.messaging",plain("엄마","언제 와",null),5100));
    idle();
    assertEquals(1,spoken.size());
  }

  @Test public void driveFlagExpiresAfter12h(){
    DriveReader.sp(app).edit().putBoolean("on",true).putLong("at",System.currentTimeMillis()-13*3600_000L).apply();
    assertFalse(DriveReader.on(app));
  }

  @Test public void groupSummaryAndOngoingSkipped(){
    Notification n=new Notification.Builder(app,"c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("카카오톡").setContentText("요약")
      .setGroup("g").setGroupSummary(true).build();
    svc.onNotificationPosted(sbn("com.kakao.talk",n,6000)); idle();
    assertTrue(spoken.isEmpty());
  }

  @Test public void rebindNeededOnlyWhenGrantedButNotConnected(){
    assertTrue(DriveReader.needRebind(true,false));
    assertFalse(DriveReader.needRebind(true,true));
    assertFalse(DriveReader.needRebind(false,false));
  }

  // ---------- v50: 방해 금지 중 읽기 · 내비 안내 소리 · 진단 ----------
  @Test public void driveReadingUsesNavigationGuidanceNotMedia(){
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","언제 와",Notification.CATEGORY_MESSAGE),7000)); idle();
    assertEquals(1,spoken.size());
    assertFalse(usages.isEmpty());
    for(int u:usages) assertEquals("방해 금지에 막히지 않는 내비 안내 소리",AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,u);
    assertFalse("내비일 때는 미디어 스트림을 적지 않음(적으면 미디어로 되돌아감)",params.get(0).containsKey(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_STREAM));
    assertEquals("nav",DriveReader.tts.lastUsage);
  }

  @Test public void navAttrsHaveNavUsageEvenThoughMediaVolume(){
    AudioAttributes a=NvTts.attrs(true);
    assertEquals(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,a.getUsage());
    assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH,a.getContentType());
    assertEquals("일반 읽기는 그대로 미디어",AudioAttributes.USAGE_MEDIA,NvTts.attrs(false).getUsage());
  }

  @Test public void readsEvenWhenDndBlocksTheNotification(){
    // 방해 금지(우선순위만, 메시지 막음): 시스템은 리스너에 Ranking.matchesInterruptionFilter=false로 알려 줌 → 그래도 읽음
    NotificationManagerSetDnd();
    StatusBarNotification s=sbn("com.samsung.android.messaging",plain("회사","회의 3시",null),7100);
    assertTrue(DriveReader.onPosted(app,s,true)); idle();
    assertEquals("회사님 문자. 회의 3시",spoken.get(0));
    assertEquals("ok",DriveReader.diagWhy);
    assertTrue("진단: 방해 금지가 막은 알림이었음",DriveReader.diagDnd);
    assertTrue(DriveReader.diagAt>0);
  }
  void NotificationManagerSetDnd(){
    android.app.NotificationManager nm=app.getSystemService(android.app.NotificationManager.class);
    try{ nm.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY); }catch(Exception e){}
  }

  @Test public void twoDifferentTextsBothRead(){
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","첫째",Notification.CATEGORY_MESSAGE),7200));
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","둘째",Notification.CATEGORY_MESSAGE),7201));
    idle();
    assertEquals(2,spoken.size());
  }

  @Test public void diagReasons(){
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","같은 말",Notification.CATEGORY_MESSAGE),7300)); idle();
    assertEquals("ok",DriveReader.diagWhy);
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","같은 말",Notification.CATEGORY_MESSAGE),7301)); idle();
    assertEquals("same",DriveReader.diagWhy);
    Notification empty=new Notification.Builder(app,"c").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("엄마").setCategory(Notification.CATEGORY_MESSAGE).build();
    svc.onNotificationPosted(sbn("kr.newniverse.sms",empty,7302));
    assertEquals("empty",DriveReader.diagWhy);
    assertEquals("건너뜀 · 2분 안 같은 내용",DriveReader.why("same"));
    assertEquals("읽음",DriveReader.why("ok"));
    assertEquals("건너뜀 · 내용 없음",DriveReader.why("empty"));
    assertEquals("못 읽음 · 음성 엔진 오류",DriveReader.why("tts"));
    String j=DriveReader.diagJson();
    assertTrue(j.contains("\"why\":\"empty\""));
    assertFalse("진단에는 문자 내용이 남지 않음",j.contains("같은 말")||j.contains("엄마"));
  }

  @Test public void ttsFailureShowsInDiag(){
    DriveReader.testMaker=(c,l,e)->{ new android.os.Handler(android.os.Looper.getMainLooper()).post(()->l.onInit(TextToSpeech.ERROR));
      return new NvTts.Eng(){ public void setAudioAttributes(AudioAttributes a){} public int setLanguage(Locale loc){ return TextToSpeech.LANG_AVAILABLE; }
        public void setOnUtteranceProgressListener(UtteranceProgressListener l){} public int speak(String t,int q,Bundle p,String id){ return TextToSpeech.ERROR; }
        public int setSpeechRate(float r){ return 0; } public void stop(){} public void shutdown(){} }; };
    DriveReader.tts=null;
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","언제 와",Notification.CATEGORY_MESSAGE),7400));
    for(int i=0;i<40;i++) ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofMillis(250));
    assertEquals("tts",DriveReader.diagWhy);
  }

  @Test public void smsAppCalendarNoticeIsNotReadAsText(){
    // 뉴니버스 문자의 「달력에 넣었어요」(일정 알림)는 문자가 아님
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("달력에 넣었어요","치과 · 내일 오후 5시",Notification.CATEGORY_EVENT),7500));
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("문자를 받지 못했어요","다시 시도",Notification.CATEGORY_ERROR),7501));
    idle();
    assertTrue(spoken.isEmpty());
  }

  @Test public void mediaVolumeZeroShowsInDiag(){
    android.media.AudioManager am=(android.media.AudioManager)app.getSystemService(android.content.Context.AUDIO_SERVICE);
    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,0,0);
    svc.onNotificationPosted(sbn("kr.newniverse.sms",plain("엄마","소리 0",Notification.CATEGORY_MESSAGE),7600)); idle();
    assertEquals("vol0",DriveReader.diagWhy);
    assertEquals("읽음 · 미디어 소리 0",DriveReader.why("vol0"));
  }

  @Test public void driveOnResetsDiag(){
    DriveReader.diag("same"); DriveReader.set(app,true);
    assertEquals(0,DriveReader.diagAt); assertEquals("",DriveReader.diagWhy);
  }
}
