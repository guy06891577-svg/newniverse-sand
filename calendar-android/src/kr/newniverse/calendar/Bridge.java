package kr.newniverse.calendar;

import android.content.Intent;
import android.net.Uri;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;

/** 화면(JS) ↔ 안드로이드 다리. JS에서는 window.NVCal.이름() */
class Bridge {
  final MainActivity a;
  final CalData d;
  Bridge(MainActivity a){ this.a=a; this.d=new CalData(a); }

  @JavascriptInterface public String appVer(){ return Nv.pkgVerJson(a); }
  @JavascriptInterface public String pending(){ return a.takePending(); }
  @JavascriptInterface public String perm(){
    JSONObject o=new JSONObject();
    try{ o.put("state",a.permState()); o.put("read",CalData.canRead(a)); o.put("write",CalData.granted(a)); }catch(Exception e){}
    return o.toString();
  }
  @JavascriptInterface public void askPerm(){ a.runOnUiThread(a::askPerm); }
  @JavascriptInterface public void openAppSettings(){
    a.runOnUiThread(()->{ try{ a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:"+a.getPackageName()))); }catch(Exception e){} });
  }
  @JavascriptInterface public void vibrate(int ms){
    try{ Vibrator v=a.getSystemService(Vibrator.class); if(v!=null) v.vibrate(VibrationEffect.createOneShot(Math.max(5,Math.min(ms,60)), VibrationEffect.DEFAULT_AMPLITUDE)); }catch(Exception e){}
  }
  @JavascriptInterface public String calendars(){ if(!CalData.canRead(a)) return "[]"; return d.calendars(); }
  @JavascriptInterface public long nvCal(){ if(!CalData.canRead(a)) return -1; return d.nvCalId(false); }
  @JavascriptInterface public String events(String from,String to,String hidden){ if(!CalData.canRead(a)) return "[]"; return d.events(from,to,hidden); }
  @JavascriptInterface public String event(String id){ try{ return d.event(Long.parseLong(id)); }catch(Exception e){ return "{\"ok\":false}"; } }
  @JavascriptInterface public String save(String json){ if(!CalData.granted(a)) return "{\"ok\":false,\"err\":\"perm\"}"; return d.save(json); }
  @JavascriptInterface public String del(String id){ if(!CalData.granted(a)) return "{\"ok\":false,\"err\":\"perm\"}"; try{ return d.delete(Long.parseLong(id)); }catch(Exception e){ return "{\"ok\":false}"; } }
}
