package kr.newniverse.clock;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.webkit.JavascriptInterface;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** 화면(JS) ↔ 안드로이드 다리. JS에서는 window.NVClock.이름() */
class Bridge {
  final Activity a;
  Bridge(Activity a){ this.a=a; }

  @JavascriptInterface public String version(){ return Nv.pkgVersionName(a); }
  @JavascriptInterface public String appVer(){ return Nv.pkgVerJson(a); }
  @JavascriptInterface public String perms(){ return Perms.json(a); }
  @JavascriptInterface public long now(){ return System.currentTimeMillis(); }

  @JavascriptInterface public void vibrate(int ms){
    try{ Vibrator v=a.getSystemService(Vibrator.class); if(v!=null) v.vibrate(VibrationEffect.createOneShot(Math.max(5,Math.min(ms,80)), VibrationEffect.DEFAULT_AMPLITUDE)); }catch(Exception e){}
  }

  @JavascriptInterface public void openPerm(String which){
    a.runOnUiThread(()->{
      try{
        Intent i=null;
        if("exact".equals(which)) i=AlarmScheduler.exactSettings(a);
        else if("notif".equals(which)) i=AlarmScheduler.notifSettings(a);
        else if("battery".equals(which)) i=AlarmScheduler.batterySettings(a);
        else if("fullScreen".equals(which)) i=AlarmScheduler.fullScreenSettings(a);
        else if("dnd".equals(which)) i=AlarmScheduler.dndSettings(a);
        else i=AlarmScheduler.appInfo(a);
        a.startActivity(i);
      }catch(Exception e){}
    });
  }

  @JavascriptInterface public void askNotif(){
    if(Build.VERSION.SDK_INT>=33){
      a.runOnUiThread(()->{ try{ a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 31); }catch(Exception e){} });
    }
  }

  @JavascriptInterface public String listAlarms(){
    try{
      AlarmStore s=ClockApp.store(a);
      Holidays hol=ClockApp.holidays(a);
      long now=System.currentTimeMillis();
      JSONArray arr=new JSONArray();
      List<AlarmItem> L=s.all();
      for(AlarmItem it:L){
        JSONObject o=new JSONObject(it.toJson());
        long t=AlarmSchedule.nextFire(it, now, ClockApp.TZ, hol);
        o.put("next", t);
        if(it.skipHoliday && t>0){
          Calendar c=Calendar.getInstance(ClockApp.TZ); c.setTimeInMillis(t);
          String hn=hol.name(c.get(Calendar.YEAR), c.get(Calendar.MONTH)+1, c.get(Calendar.DAY_OF_MONTH));
          if(hn!=null) o.put("nextHoliday", hn); // shouldn't happen
        }
        arr.put(o);
      }
      return arr.toString();
    }catch(Exception e){ return "[]"; }
  }

  @JavascriptInterface public String saveAlarm(String json){
    try{
      AlarmItem it=AlarmItem.fromJson(json);
      if(it==null) return "{\"ok\":false}";
      AlarmStore s=ClockApp.store(a);
      if(it.id<=0) it.id=s.nextId();
      it.firedOnce=false;
      if(it.snoozeUntil>0 && it.snoozeUntil<System.currentTimeMillis()) it.snoozeUntil=0;
      s.upsert(it);
      AlarmScheduler.reschedule(a);
      JSONObject o=new JSONObject();
      o.put("ok", true); o.put("id", it.id);
      long t=AlarmSchedule.nextFire(it, System.currentTimeMillis(), ClockApp.TZ, ClockApp.holidays(a));
      o.put("next", t);
      o.put("method", AlarmScheduler.lastMethod);
      o.put("exact", Perms.exact(a));
      return o.toString();
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String deleteAlarm(long id){
    try{
      ClockApp.store(a).remove(id);
      AlarmScheduler.reschedule(a);
      return "{\"ok\":true}";
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String setOn(long id, boolean on){
    try{
      AlarmStore s=ClockApp.store(a);
      AlarmItem it=s.get(id);
      if(it==null) return "{\"ok\":false}";
      it.on=on;
      if(on){ it.firedOnce=false; it.snoozeUntil=0; }
      s.upsert(it);
      AlarmScheduler.reschedule(a);
      JSONObject o=new JSONObject(); o.put("ok",true);
      o.put("next", AlarmSchedule.nextFire(it, System.currentTimeMillis(), ClockApp.TZ, ClockApp.holidays(a)));
      return o.toString();
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String timerState(){
    try{
      AlarmStore.TimerState t=ClockApp.store(a).timer();
      long now=System.currentTimeMillis();
      JSONObject o=new JSONObject();
      if(t==null){ o.put("running",false); o.put("paused",false); o.put("remain",0); return o.toString(); }
      o.put("id", t.id);
      o.put("label", t.label==null?"":t.label);
      o.put("durationMs", t.durationMs);
      o.put("running", t.running);
      o.put("paused", t.paused);
      long remain=t.paused?t.remainMs:(t.running?Math.max(0,t.deadline-now):t.remainMs);
      o.put("remain", remain);
      o.put("deadline", t.deadline);
      return o.toString();
    }catch(Exception e){ return "{\"running\":false}"; }
  }

  @JavascriptInterface public String startTimer(int sec, String label){
    try{
      int s=Math.max(1, Math.min(sec, 24*60*60));
      AlarmStore st=ClockApp.store(a);
      AlarmStore.TimerState t=new AlarmStore.TimerState();
      t.id=System.currentTimeMillis();
      t.label=label==null?"":label;
      if(t.label.length()>40) t.label=t.label.substring(0,40);
      t.durationMs=s*1000L;
      t.deadline=System.currentTimeMillis()+t.durationMs;
      t.running=true; t.paused=false; t.remainMs=t.durationMs;
      st.saveTimer(t);
      AlarmScheduler.reschedule(a);
      JSONObject o=new JSONObject(); o.put("ok",true); o.put("deadline",t.deadline); o.put("method",AlarmScheduler.lastMethod);
      return o.toString();
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String pauseTimer(){
    try{
      AlarmStore st=ClockApp.store(a);
      AlarmStore.TimerState t=st.timer();
      if(t==null||!t.running) return "{\"ok\":false}";
      t.remainMs=Math.max(0, t.deadline-System.currentTimeMillis());
      t.running=false; t.paused=true; t.deadline=0;
      st.saveTimer(t);
      AlarmScheduler.reschedule(a);
      return "{\"ok\":true,\"remain\":"+t.remainMs+"}";
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String resumeTimer(){
    try{
      AlarmStore st=ClockApp.store(a);
      AlarmStore.TimerState t=st.timer();
      if(t==null||!t.paused||t.remainMs<=0) return "{\"ok\":false}";
      t.deadline=System.currentTimeMillis()+t.remainMs;
      t.running=true; t.paused=false;
      st.saveTimer(t);
      AlarmScheduler.reschedule(a);
      return "{\"ok\":true,\"deadline\":"+t.deadline+"}";
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String addTimer(int sec){
    try{
      AlarmStore st=ClockApp.store(a);
      AlarmStore.TimerState t=st.timer();
      if(t==null) return "{\"ok\":false}";
      long add=Math.max(1, Math.min(sec, 60*60))*1000L;
      if(t.running){
        t.deadline+=add;
        t.durationMs+=add;
        t.remainMs=Math.max(0, t.deadline-System.currentTimeMillis());
      }else if(t.paused){
        t.remainMs+=add;
        t.durationMs+=add;
      }else return "{\"ok\":false}";
      st.saveTimer(t);
      AlarmScheduler.reschedule(a);
      org.json.JSONObject o=new org.json.JSONObject();
      o.put("ok",true); o.put("remain", t.remainMs); o.put("deadline", t.deadline);
      return o.toString();
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  @JavascriptInterface public String cancelTimer(){
    try{
      ClockApp.store(a).clearTimer();
      AlarmScheduler.reschedule(a);
      return "{\"ok\":true}";
    }catch(Exception e){ return "{\"ok\":false}"; }
  }

  /** 시계 탭용: 음력은 LunarCal, 공휴일은 공식 표. 절기는 화면의 kcal.js 가 덧붙여요. */
  @JavascriptInterface public String todayInfo(int y, int m, int d){
    JSONObject o=new JSONObject();
    try{
      if(y<=0){
        Calendar c=Calendar.getInstance(ClockApp.TZ);
        y=c.get(Calendar.YEAR); m=c.get(Calendar.MONTH)+1; d=c.get(Calendar.DAY_OF_MONTH);
      }
      o.put("y",y); o.put("m",m); o.put("d",d);
      try{
        LunarCal.Day L=LunarCal.solarToLunar(LunarCal.midnight(y,m,d));
        if(L!=null){
          JSONObject lo=new JSONObject();
          lo.put("y", L.ly); lo.put("m", L.lm); lo.put("d", L.ld); lo.put("leap", L.leap);
          o.put("lunar", lo);
        }
      }catch(Throwable e){}
      Holidays hol=ClockApp.holidays(a);
      if(hol.isHoliday(y,m,d)) o.put("holiday", hol.name(y,m,d));
      o.put("holidaysFrom", hol.minY);
      o.put("holidaysTo", hol.maxY);
    }catch(Exception e){}
    return o.toString();
  }

  @JavascriptInterface public String pending(){
    if(!(a instanceof MainActivity)) return "{}";
    return ((MainActivity)a).pendingJson();
  }
}
