package kr.newniverse.calendar;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Events;
import android.webkit.WebView;
import java.util.List;
import org.json.JSONObject;

/** 뉴니버스 달력 (하이브리드: 화면은 assets/www/index.html) */
public class MainActivity extends Activity {
  static final int RQ_CAL=41;
  WebView w;
  String pending="{}";
  ContentObserver obs;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    handleIntent(getIntent());
    w=new WebView(this); setContentView(w);
    Nv.setupWeb(this,w,new Bridge(this),"file:///android_asset/www/index.html");
  }

  @Override protected void onNewIntent(Intent i){
    super.onNewIntent(i);
    setIntent(i);
    handleIntent(i);
    js("window.NV_pending&&NV_pending()");
  }

  @Override protected void onResume(){
    super.onResume();
    watch(true);
    js("window.NV_resume&&NV_resume()");
  }
  @Override protected void onPause(){ watch(false); super.onPause(); }

  /** 문자·메모 앱이 일정을 넣으면 화면을 새로 그려요 */
  void watch(boolean on){
    try{
      if(on){
        if(obs!=null||!CalData.canRead(this)) return;
        obs=new ContentObserver(new Handler(Looper.getMainLooper())){
          @Override public void onChange(boolean self){ js("window.NV_changed&&NV_changed()"); }
        };
        getContentResolver().registerContentObserver(CalendarContract.CONTENT_URI,true,obs);
      } else if(obs!=null){ getContentResolver().unregisterContentObserver(obs); obs=null; }
    }catch(Exception e){ obs=null; }
  }

  @SuppressWarnings("deprecation")
  @Override public void onBackPressed(){
    if(w==null){ super.onBackPressed(); return; }
    w.evaluateJavascript("window.NV_back?NV_back():false", r->{ if(!"true".equals(r)) moveTaskToBack(true); });
  }

  void js(String s){ if(w!=null) w.post(()->{ if(w!=null) w.evaluateJavascript(s,null); }); }

  String takePending(){ String p=pending==null?"{}":pending; pending="{}"; return p; }

  void askPerm(){
    getSharedPreferences("nv",MODE_PRIVATE).edit().putBoolean("asked",true).apply();
    requestPermissions(new String[]{Manifest.permission.READ_CALENDAR,Manifest.permission.WRITE_CALENDAR},RQ_CAL);
  }
  /** granted · ask(물어볼 수 있음) · blocked(다시 묻지 않음 → 설정에서 켜야 함) */
  String permState(){
    if(CalData.granted(this)) return "granted";
    boolean asked=getSharedPreferences("nv",MODE_PRIVATE).getBoolean("asked",false);
    if(!asked) return "ask";
    boolean r=shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)||shouldShowRequestPermissionRationale(Manifest.permission.WRITE_CALENDAR);
    return r?"ask":"blocked";
  }
  @Override public void onRequestPermissionsResult(int rq,String[] p,int[] g){
    if(rq==RQ_CAL){ if(CalData.canRead(this)) watch(true); js("window.NV_perm&&NV_perm()"); }
  }

  void handleIntent(Intent i){
    JSONObject o=new JSONObject();
    try{
      if(i==null){ pending=o.toString(); return; }
      String act=i.getAction(); if(act==null) act="";
      Uri d=i.getData();
      List<String> seg=d==null?null:d.getPathSegments();
      String first=seg!=null&&!seg.isEmpty()?seg.get(0):"";
      if(Intent.ACTION_VIEW.equals(act)&&d!=null){
        if("time".equals(first)){
          long ms=-1;
          try{ if(seg.size()>1) ms=Long.parseLong(seg.get(1)); }catch(Exception e){}
          if(ms<0) ms=i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,System.currentTimeMillis());
          o.put("date",CalData.iso(CalData.localDay(ms)));
        } else if("events".equals(first)){
          long id=-1; try{ id=ContentUris.parseId(d); }catch(Exception e){}
          if(id>0){ o.put("event",id); long bt=i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,-1); if(bt>0) o.put("date",CalData.iso(CalData.localDay(bt))); }
        }
      } else if(Intent.ACTION_INSERT.equals(act)||Intent.ACTION_EDIT.equals(act)){
        long id=-1;
        if(d!=null&&"events".equals(first)&&seg.size()>1){ try{ id=ContentUris.parseId(d); }catch(Exception e){} }
        if(Intent.ACTION_EDIT.equals(act)&&id>0){ o.put("edit",id); }
        else {
          JSONObject n=new JSONObject();
          n.put("title",str(i.getStringExtra(Events.TITLE)));
          n.put("loc",str(i.getStringExtra(Events.EVENT_LOCATION)));
          n.put("desc",str(i.getStringExtra(Events.DESCRIPTION)));
          n.put("allDay",i.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY,false));
          long bt=i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,-1);
          long et=i.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME,-1);
          if(bt>0) n.put("begin",bt);
          if(et>0) n.put("end",et);
          o.put("insert",n);
        }
      }
    }catch(Exception e){}
    pending=o.toString();
  }
  static String str(String s){ return s==null?"":s; }
}
