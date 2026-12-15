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

  /* ---------- v2: 빠른 편집(사본 저장) ---------- */
  /** 결과는 NV_saved({"ok":true,"id":새번호} 또는 {"ok":false}) */
  @JavascriptInterface public void saveEdit(int kind,String id,String spec){
    try{ if(kind!=MediaData.IMG) throw new IllegalArgumentException(); a.saveCopy(MediaData.uri(kind,Long.parseLong(id)),spec); }catch(Exception e){ a.js("window.NV_saved&&NV_saved({ok:false})"); }
  }
  @JavascriptInterface public void saveEditExt(String token,String spec){
    Uri u=a.srv.external(token); if(u==null){ a.js("window.NV_saved&&NV_saved({ok:false})"); return; } a.saveCopy(u,spec);
  }

  /* ---------- v2: 즐겨찾기·메모·문서 표시 (폰 안 파일에만 저장) ---------- */
  /** {"id":[즐겨찾기0/1,문서표시-1/0/1,"메모"],…} */
  @JavascriptInterface public String notes(){
    NoteStore ns=a.notes(); StringBuilder b=new StringBuilder("{"); boolean first=true;
    synchronized(ns){ for(java.util.Map.Entry<Long,NoteStore.Note> e:ns.map.entrySet()){ NoteStore.Note n=e.getValue(); if(n.empty()) continue;
      if(!first) b.append(','); first=false;
      b.append('"').append(e.getKey()).append("\":[").append(n.fav?1:0).append(',').append(n.doc).append(',').append(org.json.JSONObject.quote(n.memo==null?"":n.memo)).append(']'); } }
    return b.append('}').toString();
  }
  /** ids "1:5,3:7" 모두 즐겨찾기 켜기/끄기 */
  @JavascriptInterface public boolean setFav(String ids,boolean on){
    NoteStore ns=a.notes(); boolean ok=true;
    synchronized(ns){ for(String p:ids.split(",")){ String[] kv=p.trim().split(":"); try{ long id=Long.parseLong(kv[kv.length-1]); if(id>0) ns.get(id).fav=on; }catch(Exception e){} }
      for(Long k:new java.util.ArrayList<>(ns.map.keySet())) if(ns.map.get(k).empty()) ns.map.remove(k);
      ok=ns.save(); }
    return ok;
  }
  @JavascriptInterface public boolean setDoc(String id,int v){ try{ return a.notes().setDoc(Long.parseLong(id),v); }catch(Exception e){ return false; } }
  @JavascriptInterface public String setMemo(String id,String memo){ try{ NoteStore ns=a.notes(); long k=Long.parseLong(id); ns.setMemo(k,memo); return ns.get(k).memo; }catch(Exception e){ return null; } }

  /* ---------- v3: 사진 속 QR 읽기 (앱 안 ML Kit 모델, 폰 안에서만) ---------- */
  /** 결과는 QR 결과 화면으로 보여 줌. 여기서는 아무것도 열지 않음 */
  @JavascriptInterface public void qrRead(int kind,String id){
    try{ if(kind!=MediaData.IMG) throw new IllegalArgumentException(); a.qrRead(MediaData.uri(kind,Long.parseLong(id))); }catch(Exception e){ a.js("window.NV_qrFail&&NV_qrFail()"); }
  }
  @JavascriptInterface public void qrReadExt(String token){
    Uri u=a.srv.external(token); if(u==null){ a.js("window.NV_qrFail&&NV_qrFail()"); return; } a.qrRead(u);
  }
}
