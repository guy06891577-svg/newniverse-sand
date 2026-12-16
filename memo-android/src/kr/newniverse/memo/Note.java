package kr.newniverse.memo;

import org.json.JSONObject;

/** 메모 한 개. 글(text)·시각·길이 + 선택 항목(소리 파일, 알림 시각). */
final class Note {
  static final String SPEECH="speech", AUDIO="audio";
  long id;            // 만든 시각(ms) — 겹치면 +1 해서 고유하게
  String text="";
  long createdAt;
  long durationMs;
  String kind=SPEECH; // speech = 받아쓴 글 · audio = 소리로만 저장(나중에 글로 옮기기)
  String audio="";    // files/audio/ 안의 파일 이름(없으면 빈 글자)
  int seg;            // 길게 말해서 60초마다 이어 저장된 경우 0,1,2…
  long remindAt;      // 0 = 알림 없음
  boolean remindExact;
  boolean reminded;   // 알림이 이미 울렸음
  long calEventId;    // 0 = 달력에 안 넣음
  boolean calNeedPerm; // 잠금 화면 등에서 달력 권한이 없어 표시만
  String calTitle="";
  String calLocation="";
  long calStart;
  String calEventIds=""; // 음력 해마다 넣은 일정들(쉼표로 이음)

  JSONObject toJson(){
    try{
      JSONObject o=new JSONObject();
      o.put("id",id); o.put("text",text); o.put("createdAt",createdAt); o.put("durationMs",durationMs);
      o.put("kind",kind); o.put("audio",audio); o.put("seg",seg);
      o.put("remindAt",remindAt); o.put("remindExact",remindExact); o.put("reminded",reminded);
      o.put("calEventId",calEventId); o.put("calEventIds",calEventIds==null?"":calEventIds); o.put("calNeedPerm",calNeedPerm); o.put("calTitle",calTitle==null?"":calTitle); o.put("calLocation",calLocation==null?"":calLocation); o.put("calStart",calStart);
      return o;
    }catch(Exception e){ throw new RuntimeException(e); }
  }
  static Note fromJson(JSONObject o){
    Note n=new Note();
    n.id=o.optLong("id"); n.text=o.optString("text",""); n.createdAt=o.optLong("createdAt"); n.durationMs=o.optLong("durationMs");
    n.kind=AUDIO.equals(o.optString("kind"))?AUDIO:SPEECH; n.audio=o.optString("audio",""); n.seg=o.optInt("seg");
    n.remindAt=o.optLong("remindAt"); n.remindExact=o.optBoolean("remindExact"); n.reminded=o.optBoolean("reminded");
    n.calEventId=o.optLong("calEventId"); n.calEventIds=o.optString("calEventIds",""); n.calNeedPerm=o.optBoolean("calNeedPerm"); n.calTitle=o.optString("calTitle",""); n.calLocation=o.optString("calLocation",""); n.calStart=o.optLong("calStart");
    return n;
  }
  /** 목록·화면용 (소리 파일 경로는 숨김) */
  JSONObject toView(){
    JSONObject o=toJson(); o.remove("audio");
    try{
      o.put("hasAudio",!audio.isEmpty());
      if(remindAt>0) o.put("remindLabel",TimePhrase.confirmWhenYear(remindAt));
      if(calEventId>0||calNeedPerm){
        o.put("calEventId",calEventId); o.put("calNeedPerm",calNeedPerm); o.put("calTitle",calTitle==null?"":calTitle);
        if(calStart>0){
          java.util.Calendar c=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Seoul")); c.setTimeInMillis(calStart);
          boolean dateOnly=c.get(java.util.Calendar.HOUR_OF_DAY)==0&&c.get(java.util.Calendar.MINUTE)==0;
          String when=dateOnly?TimePhrase.confirmDateYear(calStart):TimePhrase.confirmWhenYear(calStart);
          o.put("calLabel",(calTitle!=null&&!calTitle.isEmpty()?when+" "+calTitle:when));
        }
      }
    }catch(Exception e){}
    return o;
  }
  long[] allCalIds(){
    java.util.ArrayList<Long> a=new java.util.ArrayList<>();
    if(calEventIds!=null) for(String p:calEventIds.split(",")){
      p=p.trim(); if(p.isEmpty()) continue;
      try{ long v=Long.parseLong(p); if(v>0&&!a.contains(v)) a.add(v);}catch(Exception e){}
    }
    if(calEventId>0&&!a.contains(calEventId)) a.add(0,calEventId);
    long[] r=new long[a.size()]; for(int i=0;i<a.size();i++) r[i]=a.get(i); return r;
  }
  void setCalIds(long[] ids){
    if(ids==null||ids.length==0){ calEventId=0; calEventIds=""; return; }
    calEventId=ids[0]; StringBuilder b=new StringBuilder();
    for(int i=0;i<ids.length;i++){ if(ids[i]<=0) continue; if(b.length()>0) b.append(','); b.append(ids[i]); }
    calEventIds=b.toString();
  }
  void clearCal(){ calEventId=0; calEventIds=""; calNeedPerm=false; calTitle=""; calLocation=""; calStart=0; }
}
