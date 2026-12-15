package kr.newniverse.gallery;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.window.OnBackInvokedDispatcher;
import android.webkit.WebView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** 뉴니버스 갤러리 (하이브리드: 화면은 assets/www/index.html, 사진은 MediaServer가 내줘요) */
public class MainActivity extends Activity {
  static final int RQ_PERM=51, RQ_DEL=52;
  WebView w;
  String pending="{}";
  ContentObserver obs;
  boolean fromView=false; // 다른 앱이 사진 열기로 처음 띄웠으면, 닫을 때 앱도 같이 닫아요
  MediaServer srv;
  NoteStore notes;
  final java.util.concurrent.ExecutorService work=java.util.concurrent.Executors.newSingleThreadExecutor();
  volatile boolean saving=false;
  synchronized NoteStore notes(){ if(notes==null) notes=new NoteStore(new java.io.File(getFilesDir(),"notes.tsv")); return notes; }

  /** 빠른 편집 사본 저장(원본은 그대로). 바탕 스레드에서 하고 NV_saved로 알려요 */
  void saveCopy(Uri src,String specJson){
    if(saving){ js("window.NV_saved&&NV_saved({ok:false,busy:true})"); return; }
    saving=true;
    work.execute(()->{
      String r;
      try{ long id=EditSaver.save(this,src,EditSaver.parse(specJson)); srv.clearCache(); r="{ok:true,id:"+id+"}"; }
      catch(Throwable t){ r="{ok:false}"; }
      saving=false;
      js("window.NV_saved&&NV_saved("+r+")");
    });
  }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    srv=new MediaServer(this);
    Intent in=getIntent();
    fromView=in!=null&&Intent.ACTION_VIEW.equals(in.getAction());
    handleIntent(in);
    w=new WebView(this); setContentView(w);
    Nv.setupWeb(this,w,new Bridge(this),srv,"file:///android_asset/www/index.html");
    // Android 16(targetSdk 36)에서는 onBackPressed가 불리지 않으니 뒤로 가기 콜백을 직접 등록해요
    getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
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

  /** 사진이 새로 생기거나 지워지면 화면을 새로 그려요 */
  void watch(boolean on){
    try{
      if(on){
        if(obs!=null||!MediaData.canRead(this)) return;
        obs=new ContentObserver(new Handler(Looper.getMainLooper())){
          @Override public void onChange(boolean self){ srv.clearCache(); js("window.NV_changed&&NV_changed()"); }
        };
        getContentResolver().registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,true,obs);
        getContentResolver().registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,true,obs);
      } else if(obs!=null){ getContentResolver().unregisterContentObserver(obs); obs=null; }
    }catch(Exception e){ obs=null; }
  }

  void back(){
    if(w==null){ finish(); return; }
    w.evaluateJavascript("window.NV_back?NV_back():false",r->{ if(!"true".equals(r)){ if(fromView) finish(); else moveTaskToBack(true); } });
  }

  void js(String s){ if(w!=null) w.post(()->{ if(w!=null) w.evaluateJavascript(s,null); }); }
  String takePending(){ String p=pending==null?"{}":pending; pending="{}"; return p; }

  /* ---------- 권한 ---------- */
  void askPerm(){
    getSharedPreferences("nv",MODE_PRIVATE).edit().putBoolean("asked",true).apply();
    requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VIDEO,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED},RQ_PERM);
  }
  /** granted(full) · partial · ask(물어볼 수 있음) · blocked(다시 묻지 않음 → 설정에서 켜야 함) */
  String permJson(){
    JSONObject o=new JSONObject();
    try{
      String st=MediaData.permState(this);
      o.put("level",st);
      boolean asked=getSharedPreferences("nv",MODE_PRIVATE).getBoolean("asked",false);
      boolean rationale=shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_IMAGES)||shouldShowRequestPermissionRationale(Manifest.permission.READ_MEDIA_VIDEO);
      o.put("asked",asked);
      o.put("blocked","none".equals(st)&&asked&&!rationale);
    }catch(Exception e){}
    return o.toString();
  }
  @Override public void onRequestPermissionsResult(int rq,String[] p,int[] g){
    if(rq==RQ_PERM){ watch(false); watch(true); js("window.NV_perm&&NV_perm()"); }
  }

  /* ---------- 사진 하나에 하는 일 ---------- */
  void share(List<Uri> us,String mime){
    if(us.isEmpty()) return;
    try{
      Intent i;
      if(us.size()==1){ i=new Intent(Intent.ACTION_SEND); i.putExtra(Intent.EXTRA_STREAM,us.get(0)); i.setType(mime==null||mime.isEmpty()?"*/*":mime); }
      else { i=new Intent(Intent.ACTION_SEND_MULTIPLE); i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,new ArrayList<>(us)); i.setType(mime==null||mime.isEmpty()?"*/*":mime); }
      ClipData cd=ClipData.newRawUri(null,us.get(0)); for(int k=1;k<us.size();k++) cd.addItem(new ClipData.Item(us.get(k)));
      i.setClipData(cd);
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(Intent.createChooser(i,"공유"));
    }catch(Exception e){ js("window.NV_toast&&NV_toast('공유할 수 없어요')"); }
  }
  /** 편집은 하지 않고 삼성 갤러리·시스템 편집기로 넘겨요 */
  void edit(Uri u,String mime){
    try{
      Intent i=new Intent(Intent.ACTION_EDIT); i.setDataAndType(u,mime==null||mime.isEmpty()?"image/*":mime);
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); // 쓰기 허가는 앱이 가지고 있지 않아 못 넘겨요. 편집 앱은 새 사본으로 저장해요
      startActivity(i);
    }catch(ActivityNotFoundException e){ js("window.NV_toast&&NV_toast('편집할 수 있는 앱이 없어요')"); }
    catch(Exception e){ js("window.NV_toast&&NV_toast('편집 앱을 열 수 없어요')"); }
  }
  void playVideo(Uri u){
    try{
      Intent i=new Intent(this,VideoActivity.class); i.setAction(Intent.ACTION_VIEW); i.setDataAndType(u,"video/*");
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(i);
    }catch(Exception e){ js("window.NV_toast&&NV_toast('동영상을 열 수 없어요')"); }
  }
  /** 시스템의 확인 창을 띄워 「휴지통으로 옮기기」를 해요(30일 안에는 되돌릴 수 있어요). 결과는 NV_deleted(true/false) */
  void delete(List<Uri> us){
    if(us.isEmpty()) return;
    try{
      PendingIntent pi=MediaStore.createTrashRequest(getContentResolver(),us,true);
      startIntentSenderForResult(pi.getIntentSender(),RQ_DEL,null,0,0,0);
    }catch(Exception e){ js("window.NV_deleted&&NV_deleted(false)"); }
  }
  @Override protected void onActivityResult(int rq,int res,Intent d){
    super.onActivityResult(rq,res,d);
    if(rq==RQ_DEL) js("window.NV_deleted&&NV_deleted("+(res==RESULT_OK)+")");
  }

  /* ---------- 다른 앱이 사진을 열어 달라고 할 때 ---------- */
  void handleIntent(Intent i){
    JSONObject o=new JSONObject();
    try{
      if(i!=null&&Intent.ACTION_VIEW.equals(i.getAction())&&i.getData()!=null){
        Uri d=i.getData();
        String type=i.getType(); if(type==null) type="";
        JSONObject v=new JSONObject();
        long mid=-1;
        if("content".equals(d.getScheme())&&"media".equals(d.getAuthority())&&MediaData.canRead(this)){
          List<String> seg=d.getPathSegments();
          try{ if(seg.size()>=4&&("images".equals(seg.get(1))||"video".equals(seg.get(1)))&&"media".equals(seg.get(2))) mid=Long.parseLong(seg.get(3)); }catch(Exception e){}
          if(mid>0) v.put("id",mid).put("kind","video".equals(seg.get(1))?MediaData.VID:MediaData.IMG);
        }
        if(mid<=0){ v.put("x",srv.register(d)); }
        o.put("view",v);
      }
    }catch(Exception e){}
    pending=o.toString();
  }

  /* ---------- v3: 사진 속 QR 읽기 ---------- */
  volatile boolean qrBusy=false;
  /** 사진을 읽어 QR 내용을 찾고, 결과 화면(QrResultActivity)을 띄워요. 못 찾아도 결과 화면이 부드럽게 알려 줘요. */
  void qrRead(Uri src){
    if(qrBusy) return;
    qrBusy=true;
    js("window.NV_qrState&&NV_qrState(1)");
    work.execute(()->{
      java.util.List<String> got=null; String err=null;
      android.graphics.Bitmap bm=null;
      try{
        bm=decodeForQr(src,2400);
        if(bm==null) err="decode";
        else {
          got=kr.newniverse.qr.QrRead.fromBitmap(this,bm,20000);
          // 작게 줄인 사진에서 못 찾으면 더 큰 사진으로 한 번 더 (작은 QR)
          if(got.isEmpty()){ android.graphics.Bitmap big=decodeForQr(src,4096); if(big!=null&&(big.getWidth()!=bm.getWidth()||big.getHeight()!=bm.getHeight())){ bm.recycle(); bm=big; got=kr.newniverse.qr.QrRead.fromBitmap(this,bm,20000); } else if(big!=null&&big!=bm) big.recycle(); }
        }
      }catch(Throwable t){ err="read"; android.util.Log.w("NVGalQr","qr "+t); }
      finally{ if(bm!=null) bm.recycle(); }
      qrBusy=false;
      final java.util.List<String> g=got; final String e=err;
      runOnUiThread(()->{
        js("window.NV_qrState&&NV_qrState(0)");
        if(e!=null){ js("window.NV_qrFail&&NV_qrFail()"); return; }
        try{
          Intent i=new Intent(this,kr.newniverse.qr.QrResultActivity.class);
          i.putExtra(kr.newniverse.qr.QrResultActivity.EXTRA_RAWS,kr.newniverse.qr.QrRead.jsonArray(g));
          i.putExtra(kr.newniverse.qr.QrResultActivity.EXTRA_SRC,"photo");
          startActivity(i);
        }catch(Exception x){ js("window.NV_qrFail&&NV_qrFail()"); }
      });
    });
  }

  /** 긴 변이 max 안쪽이 되게 읽어요. ImageDecoder 가 EXIF 회전을 반영하고, 소프트웨어 비트맵이라 ML Kit 가 픽셀을 읽을 수 있어요. */
  android.graphics.Bitmap decodeForQr(Uri u,int max) throws Exception {
    android.graphics.ImageDecoder.Source s=android.graphics.ImageDecoder.createSource(getContentResolver(),u);
    return android.graphics.ImageDecoder.decodeBitmap(s,(dec,info,src)->{
      dec.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
      int w=info.getSize().getWidth(), h=info.getSize().getHeight();
      float k=Math.min(1f,(float)max/Math.max(w,h));
      if(k<1f) dec.setTargetSize(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)));
    });
  }
}
