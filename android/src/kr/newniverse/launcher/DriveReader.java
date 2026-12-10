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

  // ---- v59: 읽기 길이 규칙. 본문 400자까지는 끝까지 읽고, 넘으면 400자 안쪽의 마지막 문장 끝(없으면 마지막 공백)에서 끊고 「이하 생략, 나머지는 화면에서 보세요」 ----
  static final int READ_MAX=400;
  static final String OMIT="이하 생략, 나머지는 화면에서 보세요";
  /** 줄바꿈(\r\n·\r)은 \n 으로 맞추고 앞뒤 공백만 지움 — 문장 끝 판단에 줄바꿈을 쓰려고 지우지 않음 */
  static String rawText(CharSequence c){ return c==null?"":c.toString().replace("\r\n","\n").replace('\r','\n').trim(); }
  static boolean isSurrogatePairAt(String s,int i){ return i>0&&i<s.length()&&Character.isHighSurrogate(s.charAt(i-1))&&Character.isLowSurrogate(s.charAt(i)); }
  static boolean wordChar(char c){ return Character.isLetterOrDigit(c); }
  static boolean isPunct(char c){ return c=='.'||c=='?'||c=='!'||c=='\u3002'||c=='\uFF1F'||c=='\uFF01'; }
  static boolean closer(char c){ return c=='"'||c=='\''||c=='\u201D'||c=='\u2019'||c=='\u300D'||c=='\u300F'||c==')'||c==']'; }
  /** i 위치에서 문장 끝이 끝나면 그 끝 위치(exclusive), 아니면 -1.
   *  . ? ! 。 뒤가 공백·줄바꿈·끝·닫는 따옴표일 때. 숫자 사이(3.5)·영문 사이(example.com)의 점은 문장 끝이 아님. 「요」「다」 뒤 공백도 문장 끝. 줄바꿈도 문장 끝 */
  static int sentenceEndAt(String s,int i){
    char c=s.charAt(i);
    if(c=='\n') return i>0?i:-1;
    if((c=='요'||c=='다')&&i+1<s.length()&&Character.isWhitespace(s.charAt(i+1))) return i+1;
    if(!isPunct(c)) return -1;
    int j=i;
    while(j+1<s.length()&&isPunct(s.charAt(j+1))) j++;          // ?! ... 묶음의 끝
    char last=s.charAt(j);
    if(last=='.'){
      char p=i>0?s.charAt(i-1):' ', n=j+1<s.length()?s.charAt(j+1):' ';
      if(Character.isDigit(p)&&Character.isDigit(n)) return -1;                   // 3.5
      if(p<128&&n<128&&wordChar(p)&&wordChar(n)) return -1;                       // example.com
    }
    int k=j+1;
    while(k<s.length()&&closer(s.charAt(k))) k++;
    if(k==s.length()||Character.isWhitespace(s.charAt(k))) return k;
    return -1;
  }
  /** 본문을 읽기용으로 다듬음. 400자 이하면 전부. 넘으면 400자 안쪽 마지막 문장 끝 → 없으면 마지막 공백(단어 중간에서 끊지 않음). 이모지(서로게이트 쌍) 중간은 피함 */
  static String readText(String raw){
    String s=raw==null?"":raw.trim();
    if(s.length()<=READ_MAX) return squeeze(s);
    int lim=READ_MAX; if(isSurrogatePairAt(s,lim)) lim--;
    int cut=-1;
    for(int i=0;i<lim;i++){ int e=sentenceEndAt(s,i); if(e>0&&e<=lim) cut=e; }
    if(cut<=0){ for(int i=lim-1;i>0;i--) if(Character.isWhitespace(s.charAt(i))){ cut=i; break; } }
    if(cut<=0) cut=lim;   // 공백도 없는 한 덩어리(아주 긴 URL 등)
    String head=squeeze(s.substring(0,cut)).trim();
    while(!head.isEmpty()&&(head.endsWith(",")||head.endsWith("·"))) head=head.substring(0,head.length()-1).trim();
    String sep=head.isEmpty()||isPunct(head.charAt(head.length()-1))?" ":".";
    return head+sep+" "+OMIT;
  }
  /** 줄바꿈·여러 공백을 한 칸으로 */
  static String squeeze(String s){ return s.replaceAll("\\s+"," ").trim(); }

  /** {보낸 사람, 본문}. MessagingStyle(마지막 메시지) → 큰 글(EXTRA_BIG_TEXT) → 본문(EXTRA_TEXT) → 여러 줄(EXTRA_TEXT_LINES 마지막) 순서 */
  static String[] extract(Notification n){
    Bundle e=n==null?null:n.extras; if(e==null) return new String[]{"",""};
    String who="", text="";
    try{
      Parcelable[] ms=e.getParcelableArray(Notification.EXTRA_MESSAGES);
      if(ms!=null&&ms.length>0&&ms[ms.length-1] instanceof Bundle){
        Bundle m=(Bundle)ms[ms.length-1];
        text=rawText(m.getCharSequence("text"));
        CharSequence snd=m.getCharSequence("sender");
        if(snd==null&&android.os.Build.VERSION.SDK_INT>=28){ Object p=m.get("sender_person"); if(p instanceof android.app.Person) snd=((android.app.Person)p).getName(); }
        who=str(snd);
      }
    }catch(Exception ex){}
    if(text.isEmpty()) text=rawText(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
    if(text.isEmpty()) text=rawText(e.getCharSequence(Notification.EXTRA_TEXT));
    if(text.isEmpty()){ CharSequence[] L=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES); if(L!=null&&L.length>0) text=rawText(L[L.length-1]); }
    if(who.isEmpty()) who=str(e.getCharSequence(Notification.EXTRA_TITLE));
    if(who.isEmpty()) who=str(e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
    return new String[]{cut(who,40),text};   // v59: 본문은 자르지 않음(읽기 규칙은 readText)
  }

  static String sayFor(StatusBarNotification s){
    String[] w=extract(s.getNotification());
    if(w[1].isEmpty()) return null;
    String who=w[0].isEmpty()?"누군가":w[0];
    return ("com.kakao.talk".equals(s.getPackageName())?"카카오톡. ":"")+who+"님 문자. "+readText(w[1]);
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
  /** v59: 400자 읽기는 1분 넘게 걸릴 수 있어 45초 → 3분 (다음 문자가 앞 읽기를 끊지 않게) */
  static final long BUSY_MAX_MS=180_000L;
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
    if(busy&&System.currentTimeMillis()-busyAt>BUSY_MAX_MS) busy=false;   // 끝 소식이 안 와도 멈추지 않게
    if(!busy) next();
  }
  static void next(){
    String t=queue.poll(); if(t==null||tts==null){ busy=false; return; }
    busy=true; busyAt=System.currentTimeMillis(); last=t;
    String r=tts.speak(t,"1");   // 운전 모드는 사용자가 켠 것 → 무음 모드여도 읽음(미디어 소리)
    if("fail".equals(r)){ busy=false; queue.clear(); diagTts="fail"; if("ok".equals(diagWhy)) diagWhy="tts"; }
  }
}
