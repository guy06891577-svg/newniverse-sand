package kr.newniverse.launcher;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;

/**
 * v49 운전 모드: 문자·카카오톡 알림을 받으면 알림 서비스에서 바로 읽어 준다.
 * v48은 웹 화면(JS)이 getActiveNotifications로 다시 찾아 읽었기 때문에
 *  ① APK를 덮어 깐 뒤 알림 서비스가 다시 붙지 않으면(inst=null) 알림은 와도 아무것도 못 읽었고
 *  ② 내비 앱을 쓰는 동안(런처가 뒤에 있음) 웹 화면 쪽 처리가 늦거나 빠졌다.
 * 운전 모드 켜짐은 SharedPreferences(같은 프로세스·재시작 후에도 유지, 12시간 지나면 자동 꺼짐)에 둔다.
 * 내용은 이 폰에서 읽기만 하고 저장하거나 밖으로 보내지 않는다.
 */
final class DriveReader {
  static final String SP="nvdrive";
  static final long MAX_ON=12*3600_000L, SAME_TEXT_MS=120_000L;
  static NvTts tts;
  static NvTts.Maker testMaker;   // 시험 전용
  static volatile String last="";  // 마지막으로 읽은 문장(진단·시험)
  static final java.util.LinkedHashMap<String,Long> seen=new java.util.LinkedHashMap<String,Long>(){
    @Override protected boolean removeEldestEntry(java.util.Map.Entry<String,Long> e){ return size()>80; } };

  /** 허용은 켜져 있는데 알림 서비스가 붙어 있지 않음(APK 덮어 깐 뒤 등) → requestRebind 필요 */
  static boolean needRebind(boolean granted,boolean connected){ return granted&&!connected; }
  static SharedPreferences sp(Context c){ return c.getSharedPreferences(SP,Context.MODE_PRIVATE); }
  static void set(Context c,boolean on){ sp(c).edit().putBoolean("on",on).putLong("at",System.currentTimeMillis()).apply(); if(!on) synchronized(seen){ seen.clear(); }
    if(on){ diagAt=0; diagWhy=""; diagTts=""; diagDnd=false; } }
  static boolean on(Context c){
    SharedPreferences p=sp(c); if(!p.getBoolean("on",false)) return false;
    if(System.currentTimeMillis()-p.getLong("at",0)>MAX_ON){ set(c,false); return false; }
    return true; }

  static String str(CharSequence c){ return c==null?"":c.toString().replace('\n',' ').trim(); }
  static String cut(String s,int n){ return s.length()>n?s.substring(0,n):s; }

  /** {보낸 사람, 본문}. MessagingStyle(마지막 메시지) → 큰 글(EXTRA_BIG_TEXT) → 본문(EXTRA_TEXT) → 여러 줄(EXTRA_TEXT_LINES 마지막) 순서 */
  static String[] extract(Notification n){
    Bundle e=n==null?null:n.extras; if(e==null) return new String[]{"",""};
    String who="", text="";
    try{
      Parcelable[] ms=e.getParcelableArray(Notification.EXTRA_MESSAGES);
      if(ms!=null&&ms.length>0&&ms[ms.length-1] instanceof Bundle){
        Bundle m=(Bundle)ms[ms.length-1];
        text=str(m.getCharSequence("text"));
        CharSequence snd=m.getCharSequence("sender");
        if(snd==null&&android.os.Build.VERSION.SDK_INT>=28){ Object p=m.get("sender_person"); if(p instanceof android.app.Person) snd=((android.app.Person)p).getName(); }
        who=str(snd);
      }
    }catch(Exception ex){}
    if(text.isEmpty()) text=str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
    if(text.isEmpty()) text=str(e.getCharSequence(Notification.EXTRA_TEXT));
    if(text.isEmpty()){ CharSequence[] L=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES); if(L!=null&&L.length>0) text=str(L[L.length-1]); }
    if(who.isEmpty()) who=str(e.getCharSequence(Notification.EXTRA_TITLE));
    if(who.isEmpty()) who=str(e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
    return new String[]{cut(who,40),cut(text,160)};
  }

  static String sayFor(StatusBarNotification s){
    String[] w=extract(s.getNotification());
    if(w[1].isEmpty()) return null;
    String who=w[0].isEmpty()?"누군가":w[0];
    return ("com.kakao.talk".equals(s.getPackageName())?"카카오톡. ":"")+who+"님 문자. "+w[1];
  }

  // ---- v50 진단: 운전 화면에 「마지막 문자 몇 시 · 읽음/건너뜀 이유」를 작게 보여 줌. 내용·보낸 사람은 남기지 않음 ----
  static volatile long diagAt;          // 마지막으로 받은 문자 알림 시각(운전 모드 켜진 동안)
  static volatile String diagWhy="";    // ok / off / empty / dup / same / tts / vol0 / err
  static volatile boolean diagDnd;      // 그때 방해 금지가 그 알림을 막았는지(Ranking) — 막아도 우리는 읽음
  static volatile String diagTts="";    // 음성 결과: start / done / error / nolang / fail
  static void diag(String why){ diagAt=System.currentTimeMillis(); diagWhy=why; }
  static String diagJson(){
    try{ org.json.JSONObject o=new org.json.JSONObject();
      o.put("at",diagAt); o.put("why",diagWhy); o.put("dnd",diagDnd); o.put("tts",diagTts);
      o.put("usage",tts==null?"":tts.lastUsage);
      o.put("posted",NotifService.postedCount); o.put("live",NotifService.inst!=null);
      return o.toString(); }catch(Exception e){ return "{}"; } }
  /** 진단 문구(한국어 짧게). 시험에서 직접 확인 */
  static String why(String w){
    switch(w==null?"":w){
      case "ok": return "읽음";
      case "off": return "건너뜀 · 운전 모드 꺼짐";
      case "empty": return "건너뜀 · 내용 없음";
      case "dup": return "건너뜀 · 이미 읽은 알림";
      case "same": return "건너뜀 · 2분 안 같은 내용";
      case "tts": return "못 읽음 · 음성 엔진 오류";
      case "vol0": return "읽음 · 미디어 소리 0";
      case "err": return "못 읽음 · 오류";
      default: return "";
    }
  }

  /** 알림 서비스가 부름. 읽었으면 true. 방해 금지 중이어도(알림이 화면·소리에서 막혀도) 리스너에는 오므로 그대로 읽는다 */
  static boolean onPosted(Context c,StatusBarNotification s){ return onPosted(c,s,false); }
  static boolean onPosted(Context c,StatusBarNotification s,boolean dndBlocked){
    try{
      if(c==null||s==null||!NotifService.isMsg(s)) return false;
      if(!on(c)) return false;   // 운전 모드가 아닐 때는 기록도 하지 않음
      diagDnd=dndBlocked;
      String say=sayFor(s); if(say==null){ diag("empty"); return false; }
      long now=System.currentTimeMillis();
      String k1=s.getKey()+"@"+s.getPostTime(), k2=s.getPackageName()+"|"+say;
      synchronized(seen){
        if(seen.containsKey(k1)){ diag("dup"); return false; }
        Long t=seen.get(k2); if(t!=null&&now-t<SAME_TEXT_MS){ diag("same"); return false; }   // 같은 알림을 다시 올려도 두 번 읽지 않음
        seen.put(k1,now); seen.put(k2,now);
      }
      diag("ok");
      speak(c,say); return true;
    }catch(Exception e){ diag("err"); android.util.Log.w("NVDrive","read "+e); return false; }
  }

  // 문자 여러 개가 한꺼번에 와도(또는 음성 엔진 준비 중에 와도) 하나도 빠뜨리지 않게 차례로 읽음 (QUEUE_FLUSH로 앞 문장을 끊지 않음)
  static final java.util.ArrayDeque<String> queue=new java.util.ArrayDeque<>();
  static boolean busy; static long busyAt;
  static void speak(Context c,String t){
    if(tts==null){
      final Context app=c.getApplicationContext()!=null?c.getApplicationContext():c;
      final Handler ui=new Handler(Looper.getMainLooper());
      tts=new NvTts(new NvTts.Sink(){
        public Context ctx(){ return app; }
        public void post(Runnable r){ ui.post(r); }
        public void onTts(String type){ android.util.Log.i("NVDrive","tts "+type); diagTts=type==null?"":type;
          if("vol0".equals(type)&&"ok".equals(diagWhy)) diagWhy="vol0";
          if(("error".equals(type)||"nolang".equals(type))&&("ok".equals(diagWhy)||"vol0".equals(diagWhy))) diagWhy="tts";
          if("done".equals(type)||"error".equals(type)||"nolang".equals(type)){ ui.post(()->{ busy=false; if("done".equals(type)) next(); else queue.clear(); }); } }
      },ui);
      if(testMaker!=null) tts.maker=testMaker;
      tts.navMode=()->true;   // v50: 운전 중 읽기는 내비 안내 소리로(방해 금지에 막히지 않게)
    }
    if(queue.size()>=5) queue.pollFirst();
    queue.add(t);
    if(busy&&System.currentTimeMillis()-busyAt>45_000L) busy=false;   // 끝 소식이 안 와도 멈추지 않게
    if(!busy) next();
  }
  static void next(){
    String t=queue.poll(); if(t==null||tts==null){ busy=false; return; }
    busy=true; busyAt=System.currentTimeMillis(); last=t;
    String r=tts.speak(t,"1");   // 운전 모드는 사용자가 켠 것 → 무음 모드여도 읽음(미디어 소리)
    if("fail".equals(r)){ busy=false; queue.clear(); diagTts="fail"; if("ok".equals(diagWhy)) diagWhy="tts"; }
  }
}
