package kr.newniverse.calendar;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Instances;
import android.provider.CalendarContract.Reminders;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 휴대폰 달력(CalendarContract) 읽기·쓰기.
 * 문자 앱(CalStore)·메모 앱(MemoCal)과 똑같이 계정 이름 「뉴니버스」, 계정 종류 LOCAL 달력을 찾아 쓰고, 없으면 같은 값으로 만들어요.
 * 그래서 문자 v13이 넣은 일정이 이 앱에도 그대로 보여요. 삼성·구글 달력 일정도 함께 읽어요.
 */
final class CalData {
  static final String ACC="뉴니버스";
  static final String ACC_TYPE=CalendarContract.ACCOUNT_TYPE_LOCAL;
  static final long DAY=24L*3600*1000;

  final Context c; String err="";
  CalData(Context c){ this.c=c.getApplicationContext(); }

  static boolean granted(Context c){
    return c.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED
        && c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR)==PackageManager.PERMISSION_GRANTED;
  }
  static boolean canRead(Context c){ return c.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED; }

  static Uri asSync(Uri u){
    return u.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true")
      .appendQueryParameter(Calendars.ACCOUNT_NAME,ACC)
      .appendQueryParameter(Calendars.ACCOUNT_TYPE,ACC_TYPE).build();
  }

  static void close(Cursor q){ if(q!=null) try{ q.close(); }catch(Exception e){} }
  static String s(Cursor q,int i){ try{ String v=q.getString(i); return v==null?"":v; }catch(Exception e){ return ""; } }

  /** 「뉴니버스」 달력 번호. 없으면 create=true 일 때 문자·메모 앱과 같은 값으로 만들어요. */
  long nvCalId(boolean create){
    Cursor q=null;
    try{
      q=c.getContentResolver().query(Calendars.CONTENT_URI,new String[]{Calendars._ID},
        Calendars.ACCOUNT_NAME+"=? AND "+Calendars.ACCOUNT_TYPE+"=?",new String[]{ACC,ACC_TYPE},null);
      if(q!=null&&q.moveToFirst()) return q.getLong(0);
    }catch(Exception e){ err="cal:"+e.getClass().getSimpleName(); }
    finally{ close(q); }
    if(!create) return -1;
    try{
      ContentValues v=new ContentValues();
      v.put(Calendars.ACCOUNT_NAME,ACC); v.put(Calendars.ACCOUNT_TYPE,ACC_TYPE); v.put(Calendars.NAME,"newniverse");
      v.put(Calendars.CALENDAR_DISPLAY_NAME,"뉴니버스"); v.put(Calendars.CALENDAR_COLOR,0xFF8F6BFF);
      v.put(Calendars.CALENDAR_ACCESS_LEVEL,Calendars.CAL_ACCESS_OWNER);
      v.put(Calendars.OWNER_ACCOUNT,ACC); v.put(Calendars.SYNC_EVENTS,1); v.put(Calendars.VISIBLE,1);
      v.put(Calendars.CALENDAR_TIME_ZONE,"Asia/Seoul");
      Uri u=c.getContentResolver().insert(asSync(Calendars.CONTENT_URI),v);
      if(u==null){ err="nocal"; return -1; }
      return ContentUris.parseId(u);
    }catch(Exception e){ err="cal:"+e.getClass().getSimpleName(); return -1; }
  }

  /** 폰에 있는 달력 목록 */
  String calendars(){
    JSONArray a=new JSONArray();
    Cursor q=null;
    try{
      q=c.getContentResolver().query(Calendars.CONTENT_URI,new String[]{Calendars._ID,Calendars.CALENDAR_DISPLAY_NAME,Calendars.ACCOUNT_NAME,
          Calendars.ACCOUNT_TYPE,Calendars.CALENDAR_ACCESS_LEVEL,Calendars.VISIBLE,Calendars.CALENDAR_COLOR},null,null,Calendars._ID);
      while(q!=null&&q.moveToNext()){
        JSONObject o=new JSONObject();
        String acc=s(q,2), type=s(q,3);
        boolean nv=ACC.equals(acc)&&ACC_TYPE.equals(type);
        o.put("id",q.getLong(0)); o.put("name",nv?"뉴니버스":s(q,1)); o.put("account",acc); o.put("type",type);
        try{ o.put("color",q.isNull(6)?0:q.getInt(6)); }catch(Exception e){ o.put("color",0); }
        o.put("nv",nv); o.put("writable",q.getInt(4)>=Calendars.CAL_ACCESS_CONTRIBUTOR); o.put("visible",q.getInt(5)!=0);
        o.put("kind",nv?"뉴니버스":ACC_TYPE.equals(type)?"이 폰":type.contains("google")?"구글":type.contains("samsung")||type.contains("osp")?"삼성":"");
        a.put(o);
      }
    }catch(Exception e){ err="cals:"+e.getClass().getSimpleName(); }
    finally{ close(q); }
    return a.toString();
  }

  static int ymd(Calendar k){ return k.get(Calendar.YEAR)*10000+(k.get(Calendar.MONTH)+1)*100+k.get(Calendar.DATE); }
  static String iso(int ymd){ return String.format(java.util.Locale.ROOT,"%04d-%02d-%02d",ymd/10000,ymd/100%100,ymd%100); }
  static int parseIso(String s){
    try{ String[] p=s.trim().split("-"); return Integer.parseInt(p[0])*10000+Integer.parseInt(p[1])*100+Integer.parseInt(p[2].substring(0,2)); }catch(Exception e){ return 0; }
  }
  /** 이 폰 시간대 기준 그날 0시 */
  static long localMidnight(int ymd){
    Calendar k=Calendar.getInstance(); k.clear();
    k.set(ymd/10000,ymd/100%100-1,ymd%100,0,0,0); return k.getTimeInMillis();
  }
  static long utcMidnight(int ymd){
    Calendar k=Calendar.getInstance(TimeZone.getTimeZone("UTC")); k.clear();
    k.set(ymd/10000,ymd/100%100-1,ymd%100,0,0,0); return k.getTimeInMillis();
  }
  static int localDay(long ms){ Calendar k=Calendar.getInstance(); k.setTimeInMillis(ms); return ymd(k); }
  static int utcDay(long ms){ Calendar k=Calendar.getInstance(TimeZone.getTimeZone("UTC")); k.setTimeInMillis(ms); return ymd(k); }

  /**
   * 하루 종일 일정은 UTC 0시로 저장돼 있어서 UTC 날짜로, 시간 일정은 이 폰 시간대 날짜로 셈해요.
   * 결과: [시작 날, 끝 날] (yyyymmdd, 끝 날 포함)
   */
  static int[] daySpan(long begin,long end,boolean allDay){
    if(allDay){ int a=utcDay(begin); int b=utcDay(Math.max(begin,end-1)); return new int[]{a,Math.max(a,b)}; }
    int a=localDay(begin); int b=localDay(Math.max(begin,end-1)); return new int[]{a,Math.max(a,b)};
  }

  /** fromIso~toIso(포함) 안에 걸친 일정(반복 일정은 하나하나 펼쳐서) */
  String events(String fromIso,String toIso,String hiddenCsv){
    JSONArray out=new JSONArray();
    int from=parseIso(fromIso), to=parseIso(toIso);
    if(from<=0||to<from) return out.toString();
    Set<Long> hidden=new HashSet<>();
    if(hiddenCsv!=null) for(String p:hiddenCsv.split(",")){ try{ if(!p.trim().isEmpty()) hidden.add(Long.parseLong(p.trim())); }catch(Exception e){} }
    long b0=localMidnight(from)-DAY, b1=localMidnight(to)+2*DAY;
    Uri.Builder ub=Instances.CONTENT_URI.buildUpon();
    ContentUris.appendId(ub,b0); ContentUris.appendId(ub,b1);
    String[] proj={Instances.EVENT_ID,Instances.BEGIN,Instances.END,Instances.TITLE,Instances.EVENT_LOCATION,Instances.ALL_DAY,
        Instances.CALENDAR_ID,Instances.CALENDAR_DISPLAY_NAME,Instances.CALENDAR_ACCESS_LEVEL,Instances.RRULE,Instances.DESCRIPTION,
        Instances.STATUS};
    long nvId=nvCalId(false);
    Cursor q=null;
    try{
      q=c.getContentResolver().query(ub.build(),proj,null,null,Instances.BEGIN+" ASC");
      while(q!=null&&q.moveToNext()){
        long cal=q.getLong(6);
        if(hidden.contains(cal)) continue;
        try{ if(!q.isNull(11)&&q.getInt(11)==Events.STATUS_CANCELED) continue; }catch(Exception e){}
        long begin=q.getLong(1), end=q.getLong(2);
        boolean allDay=q.getInt(5)!=0;
        int[] sp=daySpan(begin,end,allDay);
        if(sp[1]<from||sp[0]>to) continue;
        boolean nv=nvId>0&&cal==nvId;
        JSONObject o=new JSONObject();
        o.put("id",q.getLong(0)); o.put("begin",begin); o.put("end",end);
        o.put("title",s(q,3)); o.put("loc",s(q,4)); o.put("allDay",allDay);
        o.put("cal",cal); o.put("calName",nv?"뉴니버스":s(q,7)); o.put("nv",nv);
        o.put("canEdit",q.getInt(8)>=Calendars.CAL_ACCESS_CONTRIBUTOR);
        o.put("repeat",!s(q,9).isEmpty());
        o.put("desc",s(q,10));
        o.put("sDay",iso(sp[0])); o.put("eDay",iso(sp[1]));
        out.put(o);
      }
    }catch(SecurityException e){ err="perm"; }
    catch(Exception e){ err="ev:"+e.getClass().getSimpleName(); }
    finally{ close(q); }
    return out.toString();
  }

  /** 일정 하나(고치기 화면용): 알림 몇 분 전까지 */
  String event(long id){
    JSONObject o=new JSONObject();
    Cursor q=null;
    try{
      q=c.getContentResolver().query(ContentUris.withAppendedId(Events.CONTENT_URI,id),
        new String[]{Events._ID,Events.TITLE,Events.EVENT_LOCATION,Events.DESCRIPTION,Events.DTSTART,Events.DTEND,Events.ALL_DAY,
          Events.CALENDAR_ID,Events.RRULE,Events.DURATION,Events.ACCOUNT_NAME,Events.ACCOUNT_TYPE,Events.CALENDAR_DISPLAY_NAME,Events.CALENDAR_ACCESS_LEVEL},
        null,null,null);
      if(q==null||!q.moveToFirst()){ o.put("ok",false); return o.toString(); }
      boolean allDay=q.getInt(6)!=0;
      long st=q.getLong(4);
      long en=q.isNull(5)?0:q.getLong(5);
      String dur=s(q,9);
      if(en<=0) en=st+parseDuration(dur,allDay);
      boolean nv=ACC.equals(s(q,10))&&ACC_TYPE.equals(s(q,11));
      int[] sp=daySpan(st,en,allDay);
      o.put("ok",true); o.put("id",q.getLong(0)); o.put("title",s(q,1)); o.put("loc",s(q,2)); o.put("desc",s(q,3));
      o.put("begin",st); o.put("end",en); o.put("allDay",allDay); o.put("cal",q.getLong(7));
      o.put("repeat",!s(q,8).isEmpty()); o.put("calName",nv?"뉴니버스":s(q,12)); o.put("nv",nv);
      o.put("canEdit",q.getInt(13)>=Calendars.CAL_ACCESS_CONTRIBUTOR);
      o.put("sDay",iso(sp[0])); o.put("eDay",iso(sp[1]));
    }catch(SecurityException e){ err="perm"; try{ o.put("ok",false); o.put("err","perm"); }catch(Exception x){} return o.toString(); }
    catch(Exception e){ err="ev:"+e.getClass().getSimpleName(); try{ o.put("ok",false); }catch(Exception x){} return o.toString(); }
    finally{ close(q); }
    try{ o.put("remind",reminderOf(id)); }catch(Exception e){}
    return o.toString();
  }

  static long parseDuration(String d,boolean allDay){
    // RFC5545 짧은 꼴: P1D, PT3600S, PT1H ... 모르면 하루 또는 한 시간
    try{
      if(d!=null&&d.startsWith("P")){
        long ms=0; String num=""; boolean t=false;
        for(char ch:d.substring(1).toCharArray()){
          if(ch=='T'){ t=true; continue; }
          if(Character.isDigit(ch)){ num+=ch; continue; }
          long n=num.isEmpty()?0:Long.parseLong(num); num="";
          if(ch=='W') ms+=n*7*DAY; else if(ch=='D') ms+=n*DAY; else if(ch=='H') ms+=n*3600000L; else if(ch=='M'&&t) ms+=n*60000L; else if(ch=='S') ms+=n*1000L;
        }
        if(ms>0) return ms;
      }
    }catch(Exception e){}
    return allDay?DAY:3600000L;
  }

  /** 가장 이른 알림(분). 없으면 -1 */
  int reminderOf(long id){
    Cursor q=null; int best=-1;
    try{
      q=c.getContentResolver().query(Reminders.CONTENT_URI,new String[]{Reminders.MINUTES},Reminders.EVENT_ID+"=?",new String[]{String.valueOf(id)},null);
      while(q!=null&&q.moveToNext()){ int m=q.getInt(0); if(m<0) m=10; if(m>best) best=m; }
    }catch(Exception e){}
    finally{ close(q); }
    return best;
  }

  /**
   * 넣기·고치기. j: {id(0=새로), cal(0=뉴니버스), title, loc, desc, allDay, sDay, eDay, sMin, eMin, remind(-1=없음)}
   * 돌려줌: {ok, id} 또는 {ok:false, err}
   */
  String save(String json){
    JSONObject r=new JSONObject();
    try{
      err="";
      JSONObject j=new JSONObject(json);
      long id=j.optLong("id",0);
      boolean allDay=j.optBoolean("allDay",false);
      int sd=parseIso(j.optString("sDay","")), ed=parseIso(j.optString("eDay",""));
      if(sd<=0){ r.put("ok",false); r.put("err","날짜가 비어 있어요"); return r.toString(); }
      if(ed<sd) ed=sd;
      String title=j.optString("title","").trim(); if(title.isEmpty()) title="일정";
      ContentValues v=new ContentValues();
      v.put(Events.TITLE,title);
      v.put(Events.EVENT_LOCATION,j.optString("loc","").trim());
      v.put(Events.DESCRIPTION,j.optString("desc","").trim());
      long st, en;
      if(allDay){
        st=utcMidnight(sd); en=utcMidnight(ed)+DAY;
        v.put(Events.ALL_DAY,1); v.put(Events.EVENT_TIMEZONE,"UTC");
      } else {
        int sm=Math.max(0,Math.min(1439,j.optInt("sMin",540))), em=Math.max(0,Math.min(1439,j.optInt("eMin",sm+60)));
        st=localMidnight(sd)+sm*60000L; en=localMidnight(ed)+em*60000L;
        if(en<=st) en=st+3600000L;
        v.put(Events.ALL_DAY,0); v.put(Events.EVENT_TIMEZONE,TimeZone.getDefault().getID());
      }
      v.put(Events.DTSTART,st); v.put(Events.DTEND,en);
      int remind=j.optInt("remind",-1);
      v.put(Events.HAS_ALARM,remind>=0?1:0);
      ContentResolver cr=c.getContentResolver();
      if(id<=0){
        long cal=j.optLong("cal",0);
        if(cal<=0||!writable(cal)) cal=nvCalId(true);
        if(cal<=0){ r.put("ok",false); r.put("err",err.isEmpty()?"nocal":err); return r.toString(); }
        v.put(Events.CALENDAR_ID,cal);
        Uri u=cr.insert(Events.CONTENT_URI,v);
        if(u==null){ r.put("ok",false); r.put("err","noevent"); return r.toString(); }
        id=ContentUris.parseId(u);
      } else {
        // 반복 일정은 v1에서 고치지 않아요(한 번만/전부 고르기가 필요해서)
        JSONObject cur=new JSONObject(event(id));
        if(!cur.optBoolean("ok")){ r.put("ok",false); r.put("err","없는 일정이에요"); return r.toString(); }
        if(cur.optBoolean("repeat")){ r.put("ok",false); r.put("err","repeat"); return r.toString(); }
        if(!cur.optBoolean("canEdit")){ r.put("ok",false); r.put("err","readonly"); return r.toString(); }
        int n=cr.update(ContentUris.withAppendedId(Events.CONTENT_URI,id),v,null,null);
        if(n<=0){ r.put("ok",false); r.put("err","noupdate"); return r.toString(); }
        try{ cr.delete(Reminders.CONTENT_URI,Reminders.EVENT_ID+"=?",new String[]{String.valueOf(id)}); }catch(Exception e){}
      }
      if(remind>=0){
        try{
          ContentValues rv=new ContentValues();
          rv.put(Reminders.EVENT_ID,id); rv.put(Reminders.MINUTES,remind); rv.put(Reminders.METHOD,Reminders.METHOD_ALERT);
          cr.insert(Reminders.CONTENT_URI,rv);
        }catch(Exception e){ r.put("warn","remind"); }
      }
      r.put("ok",true); r.put("id",id); r.put("sDay",iso(sd));
    }catch(SecurityException e){ try{ r.put("ok",false); r.put("err","perm"); }catch(Exception x){} }
    catch(Exception e){ try{ r.put("ok",false); r.put("err",e.getClass().getSimpleName()); }catch(Exception x){} }
    return r.toString();
  }

  boolean writable(long cal){
    Cursor q=null;
    try{
      q=c.getContentResolver().query(ContentUris.withAppendedId(Calendars.CONTENT_URI,cal),new String[]{Calendars.CALENDAR_ACCESS_LEVEL},null,null,null);
      return q!=null&&q.moveToFirst()&&q.getInt(0)>=Calendars.CAL_ACCESS_CONTRIBUTOR;
    }catch(Exception e){ return false; }
    finally{ close(q); }
  }

  String delete(long id){
    JSONObject r=new JSONObject();
    try{
      JSONObject cur=new JSONObject(event(id));
      if(!cur.optBoolean("ok")){ r.put("ok",false); r.put("err","없는 일정이에요"); return r.toString(); }
      if(!cur.optBoolean("canEdit")){ r.put("ok",false); r.put("err","readonly"); return r.toString(); }
      if(cur.optBoolean("repeat")){ r.put("ok",false); r.put("err","repeat"); return r.toString(); }
      int n=c.getContentResolver().delete(ContentUris.withAppendedId(Events.CONTENT_URI,id),null,null);
      r.put("ok",n>0);
    }catch(SecurityException e){ try{ r.put("ok",false); r.put("err","perm"); }catch(Exception x){} }
    catch(Exception e){ try{ r.put("ok",false); r.put("err",e.getClass().getSimpleName()); }catch(Exception x){} }
    return r.toString();
  }
}
