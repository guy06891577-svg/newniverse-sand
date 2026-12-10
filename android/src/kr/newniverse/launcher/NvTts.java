package kr.newniverse.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v47c: 한국어 TTS.
 * 미디어 스트림(USAGE_MEDIA / STREAM_MUSIC)으로 읽는다. USAGE_ASSISTANT는
 * 삼성(One UI)·Android 16에서 어시스턴트가 아닌 앱의 소리를 삼키는 경우가 있어 쓰지 않는다.
 * 생성·speak는 반드시 메인 스레드. 기본 엔진이 안 되면 삼성 TTS·Google TTS 순으로 시도.
 */
final class NvTts {
  interface Sink {
    Context ctx();
    void post(Runnable r);
    void onTts(String type);
  }
  interface Eng {
    void setAudioAttributes(AudioAttributes a);
    int setLanguage(Locale loc);
    void setOnUtteranceProgressListener(UtteranceProgressListener l);
    int speak(String text, int queue, Bundle params, String id);
    int setSpeechRate(float r);
    void stop();
    void shutdown();
  }
  interface Maker { Eng make(Context c, TextToSpeech.OnInitListener l, String engine); }

  static final class AndroidEng implements Eng {
    final TextToSpeech t;
    AndroidEng(TextToSpeech t){ this.t=t; }
    public void setAudioAttributes(AudioAttributes a){ t.setAudioAttributes(a); }
    public int setLanguage(Locale loc){ return t.setLanguage(loc); }
    public void setOnUtteranceProgressListener(UtteranceProgressListener l){ t.setOnUtteranceProgressListener(l); }
    public int speak(String text, int queue, Bundle params, String id){ return t.speak(text, queue, params, id); }
    public int setSpeechRate(float r){ return t.setSpeechRate(r); }
    public void stop(){ t.stop(); }
    public void shutdown(){ t.shutdown(); }
  }

  static final int WAIT_MS=3500, SPEAK_WATCH_MS=2000, RESUME_GAP_MS=350;
  /** v49: 조금 천천히(0.9) — 날짜·숫자가 뭉개지지 않게 */
  static final float RATE=0.9f;
  /** v49: 한국어 음성이 없어서 실패했는지(마지막 엔진까지) — JS에 "nolang"으로 알림 */
  boolean langMissing;
  final Sink sink; final Handler ui;
  Maker maker=(c,l,engine)->{
    TextToSpeech t=(engine==null||engine.isEmpty())?new TextToSpeech(c,l):new TextToSpeech(c,l,engine);
    return new AndroidEng(t);
  };
  /** 시험이 순서를 정할 수 있음. null이면 기본 계획(기본 엔진→삼성→Google→설치된 엔진). */
  List<String> plan;
  Eng eng;
  /** v50: 운전 모드면 내비 안내 소리(USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)로 읽음 — 방해 금지가 미디어를 막아도 들림. null이면 미디어 */
  java.util.function.BooleanSupplier navMode;
  boolean nav(){ try{ return navMode!=null&&navMode.getAsBoolean(); }catch(Exception e){ return false; } }
  /** v50 진단: 마지막으로 읽을 때 쓴 소리 종류 "nav" / "media" */
  volatile String lastUsage="";
  boolean ready, talking, failed, starting, haveFocus;
  int tries;
  String pend;
  AudioFocusRequest focusReq;
  long resumeAt;

  final Runnable waitTimeout=()->{
    if(ready||failed) return;
    starting=false;
    if(hasMoreEngines()) start();
    else finishFail();
  };
  final Runnable speakWatch=()->{
    if(talking||failed) return;
    // speak는 성공을 돌려줬지만 실제 읽기가 시작되지 않음 → 다음 엔진 또는 실패
    if(hasMoreEngines()){ ready=false; start(); }
    else finishFail();
  };

  NvTts(Sink sink, Handler ui){ this.sink=sink; this.ui=ui; }

  boolean onMain(){ return Looper.myLooper()==Looper.getMainLooper(); }
  void runMain(Runnable r){ if(onMain()) r.run(); else ui.post(r); }

  boolean muted(){
    try{
      AudioManager am=(AudioManager)sink.ctx().getSystemService(Context.AUDIO_SERVICE);
      if(am!=null && am.getRingerMode()!=AudioManager.RINGER_MODE_NORMAL) return true;
    }catch(Exception e){}
    try{
      android.app.NotificationManager nm=(android.app.NotificationManager)sink.ctx().getSystemService(Context.NOTIFICATION_SERVICE);
      if(nm!=null && nm.getCurrentInterruptionFilter()>android.app.NotificationManager.INTERRUPTION_FILTER_ALL) return true;
    }catch(Exception e){}
    return false;
  }

  boolean mediaSilent(){
    try{
      AudioManager am=(AudioManager)sink.ctx().getSystemService(Context.AUDIO_SERVICE);
      return am!=null && am.getStreamVolume(AudioManager.STREAM_MUSIC)<=0;
    }catch(Exception e){ return false; }
  }

  String state(){
    if(muted()) return "mute";
    if(talking) return "talk";
    if(failed) return "fail";
    if(ready) return "ready";
    return "wait";
  }

  String speak(String text, String force){
    final String t=text==null?"":text.trim();
    if(t.isEmpty()) return "fail";
    if(!"1".equals(force) && muted()) return "mute";
    if(failed && !starting){ tries=0; plan=null; failed=false; ready=false; langMissing=false; } // 스피커 단추·다시 묻기
    if(ready && eng!=null){
      pend=null;
      runMain(()->doSpeak(t));
      return mediaSilent()?"vol0":"ok";
    }
    pend=t;
    failed=false;
    runMain(this::start);
    if(failed && !hasMoreEngines()) return "fail";
    if(ready && eng!=null){
      pend=null;
      runMain(()->doSpeak(t));
      return mediaSilent()?"vol0":"ok";
    }
    return "wait";
  }

  // ---- v59: 긴 글 나눠 읽기 ----
  final java.util.ArrayDeque<String> chunks=new java.util.ArrayDeque<>();
  int seq; String curId="nv";
  static int testMaxLen=0;   // 시험 전용
  static int maxLen(){ if(testMaxLen>0) return testMaxLen; try{ int m=TextToSpeech.getMaxSpeechInputLength(); return m>200?m-50:3900; }catch(Throwable e){ return 3900; } }
  /** 엔진 한도 이하로 나눔: 문장 끝 → 공백 순서로 끊고, 서로게이트 쌍(이모지) 중간은 피함 */
  static java.util.List<String> splitForEngine(String t,int max){
    java.util.List<String> out=new java.util.ArrayList<>();
    String s=t==null?"":t;
    while(s.length()>max){
      int lim=max; if(lim>0&&lim<s.length()&&Character.isHighSurrogate(s.charAt(lim-1))&&Character.isLowSurrogate(s.charAt(lim))) lim--;
      int cut=-1;
      for(int i=0;i<lim;i++){ int e=DriveReader.sentenceEndAt(s,i); if(e>0&&e<=lim) cut=e; }
      if(cut<=0) for(int i=lim-1;i>0;i--) if(Character.isWhitespace(s.charAt(i))){ cut=i; break; }
      if(cut<=0) cut=lim;
      out.add(s.substring(0,cut).trim());
      s=s.substring(cut).trim();
    }
    if(!s.isEmpty()||out.isEmpty()) out.add(s);
    return out;
  }
  /** 한 조각이 끝남: 남은 조각이 있으면 이어서 읽고 true */
  boolean nextChunk(String id){
    if(chunks.isEmpty()||eng==null||!ready) return false;
    if(id!=null&&!id.equals(curId)) return !chunks.isEmpty();   // 예전 조각의 늦은 소식: 남은 조각이 있으면 끝으로 치지 않음
    String n=chunks.poll();
    try{
      Bundle b=new Bundle(); final boolean nv=nav();
      if(!nv) b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
      b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f);
      seq++; curId="nv"+seq;
      int r=eng.speak(n, TextToSpeech.QUEUE_ADD, b, curId);
      return r==TextToSpeech.SUCCESS;
    }catch(Exception e){ return false; }
  }

  void stop(){
    pend=null; chunks.clear();
    runMain(()->{
      ui.removeCallbacks(speakWatch);
      try{ if(eng!=null) eng.stop(); }catch(Exception e){}
      talking=false;
      dropFocus();
      sink.onTts("done");
    });
  }

  void onHostResume(){ resumeAt=SystemClock.uptimeMillis(); }

  void start(){
    if(!onMain()){ ui.post(this::start); return; }
    if(ready && eng!=null) return;
    if(starting && eng!=null) return;
    if(failed && !hasMoreEngines()) return;
    if(plan==null) plan=defaultPlan();
    if(tries>=plan.size()){ finishFail(); return; }
    starting=true;
    String engine=plan.get(tries);
    tries++;
    shutdownQuiet();
    ready=false;
    try{
      eng=maker.make(sink.ctx(), this::onInit, engine);
    }catch(Exception e){
      eng=null; starting=false;
      if(hasMoreEngines()) ui.post(this::start);
      else finishFail();
      return;
    }
    ui.removeCallbacks(waitTimeout);
    ui.postDelayed(waitTimeout, WAIT_MS);
  }

  void onInit(int st){
    ui.post(()->{
      starting=false;
      if(st!=TextToSpeech.SUCCESS || eng==null){
        if(hasMoreEngines()) start();
        else finishFail();
        return;
      }
      try{
        AudioAttributes attrs=attrs(nav());
        if(attrs!=null) eng.setAudioAttributes(attrs);
      }catch(Exception e){}
      int lang=TextToSpeech.LANG_NOT_SUPPORTED;
      try{ lang=eng.setLanguage(new Locale("ko","KR")); }catch(Exception e){}
      if(badLang(lang)){
        try{ lang=eng.setLanguage(Locale.KOREAN); }catch(Exception e){}
      }
      if(badLang(lang)){
        try{ lang=eng.setLanguage(Locale.KOREA); }catch(Exception e){}
      }
      if(badLang(lang)){
        langMissing=true;
        if(hasMoreEngines()) start();
        else finishFail();
        return;
      }
      langMissing=false;
      try{ eng.setSpeechRate(RATE); }catch(Exception e){}
      try{
        eng.setOnUtteranceProgressListener(new UtteranceProgressListener(){
          @Override public void onStart(String id){ ui.post(()->{ talking=true; ui.removeCallbacks(speakWatch); sink.onTts("start"); }); }
          @Override public void onDone(String id){ ui.post(()->{ if(nextChunk(id)) return; talking=false; dropFocus(); sink.onTts("done"); }); }
          @Override public void onError(String id){ ui.post(()->{ chunks.clear(); talking=false; dropFocus(); sink.onTts("error"); }); }
        });
      }catch(Exception e){}
      ready=true; failed=false;
      ui.removeCallbacks(waitTimeout);
      if(pend!=null){ String p=pend; pend=null; doSpeak(p); }
    });
  }

  boolean hasMoreEngines(){
    if(plan==null) plan=defaultPlan();
    return tries<plan.size();
  }

  List<String> defaultPlan(){
    List<String> L=new ArrayList<>();
    L.add(null); // 사용자 기본 엔진
    try{
      String def=Settings.Secure.getString(sink.ctx().getContentResolver(),"tts_default_synth");
      if(def!=null && !def.isEmpty() && !L.contains(def)) L.add(def);
    }catch(Exception e){}
    for(String p:new String[]{"com.samsung.SMT","com.google.android.tts"}) if(!L.contains(p)) L.add(p);
    try{
      Intent qi=new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
      for(ResolveInfo ri:sink.ctx().getPackageManager().queryIntentServices(qi, PackageManager.MATCH_DEFAULT_ONLY)){
        if(ri.serviceInfo==null) continue;
        String p=ri.serviceInfo.packageName;
        if(p!=null && !p.isEmpty() && !L.contains(p)) L.add(p);
      }
    }catch(Exception e){}
    return L;
  }

  static boolean badLang(int lang){
    return lang==TextToSpeech.LANG_MISSING_DATA || lang==TextToSpeech.LANG_NOT_SUPPORTED;
  }

  static AudioAttributes attrs(){ return attrs(false); }
  /**
   * v50: nav=true → USAGE_ASSISTANCE_NAVIGATION_GUIDANCE. 방해 금지(우선순위만)는 미디어(USAGE_MEDIA)를 막을 수 있지만
   * 내비 안내 소리는 막지 않는다(안드로이드 AudioAttributes.SUPPRESSIBLE_NEVER). setLegacyStreamType를 같이 부르면 용도가 미디어로
   * 바뀌어 버리므로 내비일 때는 부르지 않는다.
   */
  static AudioAttributes attrs(boolean nav){
    if(nav){
      try{
        return new AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build();
      }catch(Exception e){ return null; }
    }
    try{
      return new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .setLegacyStreamType(AudioManager.STREAM_MUSIC)
        .build();
    }catch(Exception e){ return null; }
  }

  void finishFail(){
    ready=false; failed=true; starting=false;
    ui.removeCallbacks(waitTimeout);
    ui.removeCallbacks(speakWatch);
    pend=null;
    shutdownQuiet();
    sink.onTts(langMissing?"nolang":"error");
  }

  void doSpeak(String t){
    if(!onMain()){ ui.post(()->doSpeak(t)); return; }
    if(eng==null || !ready) return;
    long gap=SystemClock.uptimeMillis()-resumeAt;
    if(resumeAt>0 && gap>=0 && gap<RESUME_GAP_MS){
      ui.postDelayed(()->doSpeakNow(t), RESUME_GAP_MS-gap);
      return;
    }
    doSpeakNow(t);
  }

  void doSpeakNow(String t){
    if(eng==null || !ready) return;
    if(mediaSilent()) sink.onTts("vol0");
    final boolean nv=nav();
    try{ AudioAttributes a=attrs(nv); if(a!=null) eng.setAudioAttributes(a); }catch(Exception e){}   // 운전 모드를 중간에 켜고 꺼도 맞는 소리로
    lastUsage=nv?"nav":"media";
    takeFocus();
    try{
      Bundle b=new Bundle();
      if(!nv) b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);   // 내비일 때 스트림을 적으면 미디어로 되돌아갈 수 있어 뺌
      b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f);
      // v59: 엔진이 한 번에 받는 길이(getMaxSpeechInputLength, 보통 4000자)를 넘으면 나눠서 이어 읽음
      chunks.clear(); seq++;
      java.util.List<String> parts=splitForEngine(t, maxLen());
      String first=parts.get(0); for(int k=1;k<parts.size();k++) chunks.add(parts.get(k));
      curId="nv"+seq;
      int r=eng.speak(first, TextToSpeech.QUEUE_FLUSH, b, curId);
      if(r!=TextToSpeech.SUCCESS){ chunks.clear(); dropFocus(); sink.onTts("error"); return; }
      ui.removeCallbacks(speakWatch);
      ui.postDelayed(speakWatch, SPEAK_WATCH_MS);
    }catch(Exception e){ dropFocus(); sink.onTts("error"); }
  }

  void takeFocus(){
    try{
      AudioManager am=(AudioManager)sink.ctx().getSystemService(Context.AUDIO_SERVICE);
      if(am==null) return;
      AudioAttributes a=attrs(nav());
      if(Build.VERSION.SDK_INT>=26){
        AudioFocusRequest.Builder b=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
          .setAcceptsDelayedFocusGain(false)
          .setOnAudioFocusChangeListener(i->{});
        if(a!=null) b.setAudioAttributes(a);
        focusReq=b.build();
        am.requestAudioFocus(focusReq);
        haveFocus=true;
      }else{
        am.requestAudioFocus(i->{}, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        haveFocus=true;
      }
    }catch(Exception e){}
  }

  void dropFocus(){
    if(!haveFocus) return;
    try{
      AudioManager am=(AudioManager)sink.ctx().getSystemService(Context.AUDIO_SERVICE);
      if(am==null){ haveFocus=false; focusReq=null; return; }
      if(Build.VERSION.SDK_INT>=26 && focusReq!=null) am.abandonAudioFocusRequest(focusReq);
      else am.abandonAudioFocus(null);
    }catch(Exception e){}
    haveFocus=false; focusReq=null;
  }

  void shutdownQuiet(){
    dropFocus();
    ui.removeCallbacks(speakWatch);
    Eng old=eng; eng=null; ready=false; talking=false;
    if(old!=null) try{ old.stop(); old.shutdown(); }catch(Exception e){}
  }

  void destroy(){
    pend=null;
    ui.removeCallbacks(waitTimeout);
    ui.removeCallbacks(speakWatch);
    starting=false;
    shutdownQuiet();
  }

  /** 텍스트 음성 변환 설정 화면. 못 열면 접근성 설정으로. */
  static boolean openSettings(Context c){
    if(c==null) return false;
    Intent[] list=new Intent[]{
      new Intent("com.android.settings.TTS_SETTINGS"),
      new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
      new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    };
    for(Intent i:list){
      try{
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(i.resolveActivity(c.getPackageManager())==null && !("com.android.settings.TTS_SETTINGS".equals(i.getAction()))) continue;
        c.startActivity(i); return true;
      }catch(Exception e){}
    }
    return false;
  }
}
