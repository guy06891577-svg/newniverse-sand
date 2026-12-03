package kr.newniverse.gallery;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import java.util.List;

/** 화면(JS) ↔ 안드로이드 다리. JS에서는 window.NVGal.이름() */
class Bridge {
  final MainActivity a;
  final MediaData d;
  Bridge(MainActivity a){ this.a=a; this.d=new MediaData(a); }

  @JavascriptInterface public String appVer(){ return Nv.pkgVerJson(a); }
  @JavascriptInterface public String pending(){ return a.takePending(); }
  @JavascriptInterface public String perm(){ return a.permJson(); }
  @JavascriptInterface public void askPerm(){ a.runOnUiThread(a::askPerm); }
  @JavascriptInterface public void openAppSettings(){
    a.runOnUiThread(()->{ try{ a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName()))); }catch(Exception e){} });
  }
  @JavascriptInterface public String list(){ if(!MediaData.canRead(a)) return "{\"n\":0,\"b\":[],\"i\":[]}"; try{ return d.list(); }catch(Exception e){ return "{\"n\":0,\"b\":[],\"i\":[],\"err\":1}"; } }
  @JavascriptInterface public String info(int kind,String id){ try{ return d.info(kind,Long.parseLong(id)); }catch(Exception e){ return "{\"ok\":false}"; } }
  @JavascriptInterface public void share(String ids,String mime){ List<Uri> us=MediaData.parse(ids); a.runOnUiThread(()->a.share(us,mime)); }
  @JavascriptInterface public void edit(int kind,String id,String mime){
    try{ Uri u=MediaData.uri(kind,Long.parseLong(id)); a.runOnUiThread(()->a.edit(u,mime)); }catch(Exception e){}
  }
  @JavascriptInterface public void play(String id){
    try{ Uri u=MediaData.uri(MediaData.VID,Long.parseLong(id)); a.runOnUiThread(()->a.playVideo(u)); }catch(Exception e){}
  }
  @JavascriptInterface public void del(String ids){ List<Uri> us=MediaData.parse(ids); a.runOnUiThread(()->a.delete(us)); }
  /** 다른 앱이 연 사진을 닫을 때: 앱도 같이 닫아요 */
  @JavascriptInterface public void closeIfExternal(){ a.runOnUiThread(()->{ if(a.fromView) a.finish(); }); }
  /** 다른 앱이 열어 준 사진(content://…)은 번호표로 다뤄요: 공유·편집만 */
  @JavascriptInterface public void shareExt(String token){ Uri u=a.srv.external(token); if(u!=null){ java.util.ArrayList<Uri> l=new java.util.ArrayList<>(); l.add(u); a.runOnUiThread(()->a.share(l,"image/*")); } }
  @JavascriptInterface public void editExt(String token){ Uri u=a.srv.external(token); if(u!=null) a.runOnUiThread(()->a.edit(u,null)); }
}
