package kr.newniverse.launcher;

import android.app.Application;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class NvTtsTest {
  Application app;
  Handler ui;
  List<String> ev;
  NvTts tts;

  @Before public void setUp(){
    app=RuntimeEnvironment.getApplication();
    ui=new Handler(Looper.getMainLooper());
    ev=new ArrayList<>();
    tts=new NvTts(new NvTts.Sink(){
      public Context ctx(){ return app; }
      public void post(Runnable r){ ui.post(r); }
      public void onTts(String type){ ev.add(type); }
    }, ui);
    tts.plan=new ArrayList<>(Arrays.asList((String)null, "other"));
    AudioManager am=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
    am.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
    am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)/2, 0);
  }

  void idle(){ ShadowLooper.shadowMainLooper().idle(); }

  static class Fake implements NvTts.Eng {
    int lang=TextToSpeech.LANG_COUNTRY_AVAILABLE;
    int speakResult=TextToSpeech.SUCCESS;
    String spoken;
    AudioAttributes attrs;
    Bundle params;
    UtteranceProgressListener lis;
    public void setAudioAttributes(AudioAttributes a){ attrs=a; }
    public int setLanguage(Locale loc){ return lang; }
    public void setOnUtteranceProgressListener(UtteranceProgressListener l){ lis=l; }
    public int speak(String text, int queue, Bundle p, String id){
      spoken=text; params=p;
      if(speakResult==TextToSpeech.SUCCESS && lis!=null) lis.onStart(id);
      return speakResult;
    }
    float rate=1f;
    public int setSpeechRate(float r){ rate=r; return TextToSpeech.SUCCESS; }
    public void stop(){}
    public void shutdown(){}
  }

  @Test public void successSpeaksPendingAfterInit(){
    AtomicReference<Fake> fake=new AtomicReference<>();
    tts.maker=(c,l,e)->{
      Fake f=new Fake(); fake.set(f);
      ui.post(()->l.onInit(TextToSpeech.SUCCESS));
      return f;
    };
    String r=tts.speak("추석은 내년 9월 15일이에요","0");
    assertEquals("wait", r);
    idle();
    assertTrue(tts.ready);
    assertEquals("추석은 내년 9월 15일이에요", fake.get().spoken);
    assertTrue(ev.contains("start"));
    assertEquals("ok", tts.speak("다시 읽어 주세요","1"));
    idle();
    assertEquals("다시 읽어 주세요", fake.get().spoken);
  }

  @Test public void speakUsesMediaStreamNotAssistant(){
    AtomicReference<Fake> fake=new AtomicReference<>();
    tts.maker=(c,l,e)->{
      Fake f=new Fake(); fake.set(f);
      ui.post(()->l.onInit(TextToSpeech.SUCCESS));
      return f;
    };
    tts.speak("안녕","0");
    idle();
    assertNotNull(fake.get().attrs);
    assertEquals(AudioAttributes.USAGE_MEDIA, fake.get().attrs.getUsage());
    assertNotNull(fake.get().params);
    assertEquals(AudioManager.STREAM_MUSIC, fake.get().params.getInt(TextToSpeech.Engine.KEY_PARAM_STREAM));
  }

  @Test public void initErrorRetriesOnceThenFail(){
    AtomicInteger n=new AtomicInteger();
    tts.maker=(c,l,e)->{
      n.incrementAndGet();
      ui.post(()->l.onInit(TextToSpeech.ERROR));
      return new Fake();
    };
    String r=tts.speak("안녕하세요","0");
    assertEquals("wait", r);
    idle();
    assertEquals(2, n.get());
    assertTrue(tts.failed);
    assertTrue(ev.contains("error"));
    // 다시 말하면 처음부터 재시도
    assertEquals("wait", tts.speak("또","0"));
  }

  @Test public void langMissingRetriesOnceThenFail(){
    AtomicInteger n=new AtomicInteger();
    tts.maker=(c,l,e)->{
      n.incrementAndGet();
      Fake f=new Fake(); f.lang=TextToSpeech.LANG_MISSING_DATA;
      ui.post(()->l.onInit(TextToSpeech.SUCCESS));
      return f;
    };
    tts.speak("절기","0");
    idle();
    assertEquals(2, n.get());
    assertTrue(tts.failed);
    assertEquals("fail", tts.state());
    assertTrue("한국어 음성이 없으면 nolang 으로 알림", ev.contains("nolang"));
    assertFalse(ev.contains("error"));
  }

  @Test public void rateIsPoint9AndSpeakOnlyAfterInitOnce(){
    AtomicReference<Fake> fake=new AtomicReference<>();
    List<Runnable> inits=new ArrayList<>();
    AtomicInteger speaks=new AtomicInteger();
    tts.maker=(c,l,e)->{
      Fake f=new Fake(){ @Override public int speak(String text,int q,Bundle p,String id){ speaks.incrementAndGet(); assertEquals(TextToSpeech.QUEUE_FLUSH,q); return super.speak(text,q,p,id); } };
      fake.set(f); inits.add(()->l.onInit(TextToSpeech.SUCCESS)); return f;
    };
    assertEquals("wait", tts.speak("추석은 내년 구월 십오일 수요일이에요. 음력으로 팔월 십오일이에요.","0"));
    idle();
    assertEquals("초기화 전에는 말하지 않음", 0, speaks.get());
    inits.get(0).run(); idle();
    assertEquals("한 문장을 한 번에", 1, speaks.get());
    assertEquals(0.9f, fake.get().rate, 0.001f);
    assertEquals("추석은 내년 구월 십오일 수요일이에요. 음력으로 팔월 십오일이에요.", fake.get().spoken);
  }

  @Test public void waitTimeoutRetriesThenFails(){
    AtomicInteger n=new AtomicInteger();
    tts.maker=(c,l,e)->{ n.incrementAndGet(); return new Fake(); };
    assertEquals("wait", tts.speak("날씨","0"));
    ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(3600));
    assertEquals(2, n.get());
    ShadowLooper.shadowMainLooper().idleFor(Duration.ofMillis(3600));
    assertTrue(tts.failed);
    assertTrue(ev.contains("error"));
  }

  @Test public void mutedReturnsMuteAndForceStillSpeaks(){
    AudioManager am=(AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
    am.setRingerMode(AudioManager.RINGER_MODE_VIBRATE);
    AtomicReference<Fake> fake=new AtomicReference<>();
    tts.maker=(c,l,e)->{
      Fake f=new Fake(); fake.set(f);
      ui.post(()->l.onInit(TextToSpeech.SUCCESS));
      return f;
    };
    assertEquals("mute", tts.speak("추석 언제야","0"));
    idle();
    assertTrue(fake.get()==null || fake.get().spoken==null);
    tts.start(); idle();
    assertEquals("ok", tts.speak("추석 언제야","1"));
    idle();
    assertEquals("추석 언제야", fake.get().spoken);
  }
}
