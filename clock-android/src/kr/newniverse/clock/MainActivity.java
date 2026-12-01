package kr.newniverse.clock;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/** 시계 · 알람 · 타이머 · 스톱워치 (하이브리드: 화면은 assets/www/index.html) */
public class MainActivity extends Activity {
  WebView w;
  String pending="{}";

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    try{ ClockApp.holidays(this); }catch(Throwable e){}
    AlarmScheduler.ensureChannels(this);
    handleIntent(getIntent(), true);
    w=new WebView(this); setContentView(w);
    Nv.setupWeb(this,w,new Bridge(this),"file:///android_asset/www/index.html");
    try{ AlarmScheduler.reschedule(this); }catch(Throwable e){}
  }

  @Override protected void onNewIntent(Intent i){
    super.onNewIntent(i);
    setIntent(i);
    handleIntent(i, false);
    js("window.NV_pending&&NV_pending()");
  }

  @Override protected void onResume(){
    super.onResume();
    js("window.NV_resume&&NV_resume()");
  }

  @SuppressWarnings("deprecation")
  @Override public void onBackPressed(){
    if(w==null){ super.onBackPressed(); return; }
    w.evaluateJavascript("window.NV_back?NV_back():false", r->{ if(!"true".equals(r)) moveTaskToBack(true); });
  }

  void js(String s){ if(w!=null) w.post(()->{ if(w!=null) w.evaluateJavascript(s,null); }); }

  String pendingJson(){ return pending==null?"{}":pending; }

  void handleIntent(Intent i, boolean first){
    JSONObject o=new JSONObject();
    try{
      if(i==null){ pending=o.toString(); return; }
      String act=i.getAction();
      if(act==null) act="";
      if(AlarmClock.ACTION_SHOW_ALARMS.equals(act) || Intent.ACTION_MAIN.equals(act) && i.hasCategory(Intent.CATEGORY_LAUNCHER)){
        if(AlarmClock.ACTION_SHOW_ALARMS.equals(act)) o.put("tab","alarm");
      }
      if(AlarmClock.ACTION_SET_ALARM.equals(act)){
        int hour=i.getIntExtra(AlarmClock.EXTRA_HOUR, -1);
        int min=i.getIntExtra(AlarmClock.EXTRA_MINUTES, 0);
        String msg=i.getStringExtra(AlarmClock.EXTRA_MESSAGE);
        boolean skip=i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false);
        boolean vibe=i.getBooleanExtra(AlarmClock.EXTRA_VIBRATE, true);
        ArrayList<Integer> days=null;
        try{ days=i.getIntegerArrayListExtra(AlarmClock.EXTRA_DAYS); }catch(Throwable e){}
        if(hour>=0 && hour<=23 && min>=0 && min<=59){
          if(skip){
            AlarmItem a=new AlarmItem();
            a.hour=hour; a.minute=min;
            a.label=msg==null?"":msg;
            a.vibrate=vibe;
            a.on=true;
            if(days!=null){
              for(Integer d:days) if(d!=null && d>=Calendar.SUNDAY && d<=Calendar.SATURDAY && !a.days.contains(d)) a.days.add(d);
              a.days.sort(Integer::compareTo);
            }
            AlarmStore s=ClockApp.store(this);
            a.id=s.nextId();
            s.upsert(a);
            AlarmScheduler.reschedule(this);
            o.put("tab","alarm");
            o.put("saved", a.id);
            o.put("toast", a.timeLabel()+" 알람을 넣었어요");
          } else {
            o.put("tab","alarm");
            o.put("editHour", hour);
            o.put("editMinute", min);
            if(msg!=null) o.put("editLabel", msg);
            if(days!=null){
              JSONArray arr=new JSONArray();
              for(Integer d:days) if(d!=null) arr.put(d);
              o.put("editDays", arr);
            }
          }
        } else {
          o.put("tab","alarm");
          o.put("edit", true);
        }
      }
      if(AlarmClock.ACTION_SET_TIMER.equals(act)){
        int len=i.getIntExtra(AlarmClock.EXTRA_LENGTH, -1);
        String msg=i.getStringExtra(AlarmClock.EXTRA_MESSAGE);
        boolean skip=i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, false);
        o.put("tab","timer");
        if(len>0 && len<=24*60*60){
          if(skip){
            AlarmStore st=ClockApp.store(this);
            AlarmStore.TimerState t=new AlarmStore.TimerState();
            t.id=System.currentTimeMillis();
            t.label=msg==null?"":msg;
            t.durationMs=len*1000L;
            t.deadline=System.currentTimeMillis()+t.durationMs;
            t.running=true; t.paused=false; t.remainMs=t.durationMs;
            st.saveTimer(t);
            AlarmScheduler.reschedule(this);
            o.put("timerStarted", true);
            o.put("toast", (len>=60?(len/60)+"분 ":len+"초 ")+"타이머를 시작했어요");
          } else {
            o.put("timerSec", len);
            if(msg!=null) o.put("timerLabel", msg);
          }
        }
      }
    }catch(Exception e){}
    pending=o.toString();
  }

  @Override public void onRequestPermissionsResult(int code, String[] p, int[] r){
    super.onRequestPermissionsResult(code,p,r);
    js("window.NV_resume&&NV_resume()");
  }

  @Override protected void onDestroy(){ if(w!=null){ w.destroy(); w=null; } super.onDestroy(); }
}
