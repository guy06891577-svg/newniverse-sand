package kr.newniverse.phone;

import android.content.Context;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.telecom.Call;
import java.util.*;

/**
 * v13 전화가 울릴 때 그 번호와 주고받은 예전 문자를 한국어로 읽어 줘요.
 * 안전장치: 받으면(ACTIVE)·거절·끊김·통화 화면이 닫히면 바로 멈춤, 무음·진동이면 소리 없음(이어폰 제외),
 * 통화 중 두 번째 전화는 화면만, 같은 통화는 한 번만, 상황 모드로 조용히 처리하는 전화는 읽지 않음.
 */
final class SmsSpeaker {
  private SmsSpeaker(){}
  static final Handler H=new Handler(Looper.getMainLooper());
  static TextToSpeech tts; static boolean ready, failed;
  static final Set<Integer> spoken=Collections.synchronizedSet(new HashSet<>());
  static volatile int speakingId;      // 지금 읽으려고 준비 중이거나 읽는 중인 통화
  static volatile boolean speaking;
  static Runnable pending;
  static String pendingText; static int pendingId;

  static int id(Call c){ return System.identityHashCode(c); }

  static boolean headset(Context c){
    try{
      AudioManager am=c.getSystemService(AudioManager.class); if(am==null) return false;
      for(AudioDeviceInfo d:am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
        int t=d.getType();
        if(t==AudioDeviceInfo.TYPE_WIRED_HEADSET||t==AudioDeviceInfo.TYPE_WIRED_HEADPHONES||t==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
          ||t==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||t==AudioDeviceInfo.TYPE_USB_HEADSET||t==AudioDeviceInfo.TYPE_BLE_HEADSET
          ||t==AudioDeviceInfo.TYPE_HEARING_AID) return true;
      }
    }catch(Throwable e){}
    return false;
  }

  static boolean otherBusy(Call self){
    synchronized(CallService.calls){ for(Call c:CallService.calls){ if(c==self) continue; int s=CallService.st(c);
      if(s==Call.STATE_ACTIVE||s==Call.STATE_HOLDING||s==Call.STATE_DIALING||s==Call.STATE_CONNECTING) return true; } }
    return false;
  }
  static boolean quiet(Call c){ try{ CallTracker.Track t=CallService.tracker.get(c); return t!=null&&t.quiet; }catch(Exception e){ return false; } }

  /** 전화가 울리기 시작했거나 번호 정보가 늦게 왔을 때 (메인 스레드) */
  static void maybeSpeak(Context ctx,Call c){
    try{
      if(c==null||CallService.st(c)!=Call.STATE_RINGING) return;
      int cid=id(c); if(spoken.contains(cid)||speakingId==cid) return;
      Context app=ctx.getApplicationContext();
      String num=CallService.num(c);
      boolean hidden=c.getDetails().getHandlePresentation()!=android.telecom.TelecomManager.PRESENTATION_ALLOWED;
      int rm=AudioManager.RINGER_MODE_NORMAL; try{ rm=app.getSystemService(AudioManager.class).getRingerMode(); }catch(Throwable e){}
      // 문자 조회 전에 먼저 막을 수 있는 조건은 먼저 확인
      SmsSpeakRules.Why pre=SmsSpeakRules.decide(SmsBeforeCall.on(app),true,false,otherBusy(c),quiet(c),rm,headset(app),"x");
      if(pre!=SmsSpeakRules.Why.SPEAK){ if(pre!=SmsSpeakRules.Why.NO_TEXT) spoken.add(cid); return; }
      if(hidden||num.isEmpty()) return;   // 번호가 늦게 올 수 있어 기록하지 않고 다음 변경 때 다시 봄
      spoken.add(cid);
      final int fcid=cid;
      new Thread(()->{
        String text="";
        try{ text=SmsBeforeCall.forNumber(app,num,"ok").optString("speech",""); }catch(Throwable e){}
        final String ft=text;
        H.post(()->{
          if(ft.isEmpty()||!stillRinging(c)) return;
          int rm2=AudioManager.RINGER_MODE_NORMAL; try{ rm2=app.getSystemService(AudioManager.class).getRingerMode(); }catch(Throwable e){}
          if(SmsSpeakRules.decide(SmsBeforeCall.on(app),true,false,otherBusy(c),quiet(c),rm2,headset(app),ft)!=SmsSpeakRules.Why.SPEAK) return;
          speakingId=fcid; pendingText=ft; pendingId=fcid;
          // 벨소리가 먼저 한 번 울린 뒤 읽기 시작하도록 0.7초 기다려요. 기다리는 사이 받거나 끊으면 읽지 않아요.
          pending=()->{ pending=null; if(speakingId!=fcid||!stillRinging(c)||otherBusy(c)){ speakingId=0; return; } start(app,ft,fcid); };
          H.postDelayed(pending,SmsSpeakRules.DELAY_MS);
          CallService.tell();
        });
      },"nv-smsread").start();
    }catch(Throwable e){}
  }

  static boolean stillRinging(Call c){ try{ return CallService.calls.contains(c)&&CallService.st(c)==Call.STATE_RINGING; }catch(Exception e){ return false; } }

  static void start(Context app,String text,int cid){
    try{
      if(tts==null&&!failed){
        pendingText=text; pendingId=cid;
        tts=new TextToSpeech(app,st->{ H.post(()->{
          if(st==TextToSpeech.SUCCESS){ ready=true; setup(); if(speakingId==pendingId&&pendingId!=0&&pendingText!=null) say(pendingText,pendingId); }
          else { failed=true; speakingId=0; speaking=false; CallService.tell(); }
        }); });
        return;
      }
      if(ready) say(text,cid);
    }catch(Throwable e){ speakingId=0; }
  }

  static void setup(){
    try{
      tts.setLanguage(Locale.KOREAN);
      // 소리 갈래: USAGE_MEDIA(미디어 소리).
      //  - 벨소리 갈래(USAGE_NOTIFICATION_RINGTONE)는 벨소리와 같은 줄기를 써서 서로 묻히기 쉽고, 무음에서 막히는 방식도 기기마다 달라요.
      //  - 접근성 갈래는 통화·벨소리 위로 끼어드는 정도가 기기마다 달라요.
      //  - 미디어 갈래는 벨소리와 다른 줄기라 겹쳐도 둘 다 들리고, 이어폰이 연결돼 있으면 이어폰으로 가요.
      //  무음·진동 여부는 안드로이드에 맡기지 않고 우리가 먼저 확인해요(SmsSpeakRules). 소리 크기 양보(오디오 포커스)는 요청하지 않아 벨소리를 줄이지 않아요.
      tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
      tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
        @Override public void onStart(String u){ H.post(()->{ speaking=true; CallService.tell(); }); }
        @Override public void onDone(String u){ H.post(()->{ speaking=false; speakingId=0; CallService.tell(); }); }
        @Override public void onError(String u){ H.post(()->{ speaking=false; speakingId=0; CallService.tell(); }); }
        @Override public void onStop(String u,boolean interrupted){ H.post(()->{ speaking=false; speakingId=0; CallService.tell(); }); }
      });
    }catch(Throwable e){}
  }

  static void say(String text,int cid){
    try{
      if(speakingId!=cid) return;
      int r=tts.speak(text,TextToSpeech.QUEUE_FLUSH,null,"nvSms"+cid);
      if(r!=TextToSpeech.SUCCESS){ speakingId=0; speaking=false; }
      else speaking=true;
      CallService.tell();
    }catch(Throwable e){ speakingId=0; speaking=false; }
  }

  /** 바로 멈춤 */
  static void stop(){
    try{
      if(pending!=null){ H.removeCallbacks(pending); pending=null; }
      boolean was=speakingId!=0||speaking;
      speakingId=0; pendingText=null; pendingId=0;
      if(tts!=null&&ready) tts.stop();
      speaking=false;
      if(was) CallService.tell();
    }catch(Throwable e){}
  }

  /** 통화 상태가 바뀔 때마다: 읽던 전화가 더 이상 울리지 않으면(받음·거절·끊김) 멈춤. 다른 통화가 시작돼도 멈춤 */
  static void onCallsChanged(){
    try{
      int sid=speakingId; if(sid==0) { if(CallService.calls.isEmpty()) spoken.clear(); return; }
      boolean ringing=false;
      synchronized(CallService.calls){ for(Call c:CallService.calls) if(id(c)==sid&&CallService.st(c)==Call.STATE_RINGING) ringing=true; }
      if(!ringing) stop();
      else { Call rc=CallService.ringing(); if(rc!=null&&otherBusy(rc)) stop(); }
    }catch(Throwable e){}
  }

  static boolean isSpeaking(){ return speaking||speakingId!=0; }
  static int speakingCall(){ return speakingId; }
}
