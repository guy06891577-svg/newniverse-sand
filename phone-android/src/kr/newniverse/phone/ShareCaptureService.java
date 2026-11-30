package kr.newniverse.phone;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.nio.ByteBuffer;

/** 허용을 받은 뒤, 가장자리 「찍기」 단추(또는 알림)를 누를 때까지 기다렸다가 한 장만 찍고 바로 끝냄 */
public class ShareCaptureService extends Service {
  static final String ACT_START="kr.newniverse.phone.SHARE_START";
  static final String ACT_SHOT="kr.newniverse.phone.SHARE_SHOT";
  static final String ACT_CANCEL="kr.newniverse.phone.SHARE_CANCEL";
  static final int N=21;
  static final long WAIT_MS=10*60*1000L;

  final Handler h=new Handler(Looper.getMainLooper());
  MediaProjection proj;
  ImageReader reader;
  VirtualDisplay vd;
  boolean shooting, startedFg;
  ShareShotBubble bubble;

  final MediaProjection.Callback cb=new MediaProjection.Callback(){
    @Override public void onStop(){ h.post(()->teardown(false)); }
  };

  @Override public int onStartCommand(Intent i,int flags,int id){
    String a=i==null?null:i.getAction();
    if(ACT_CANCEL.equals(a)||i==null){ cancel(); return START_NOT_STICKY; }
    if(ACT_SHOT.equals(a)){ h.removeCallbacks(timeout); beginShot(); return START_STICKY; }
    if(!startedFg){ if(!fg(waitNotif("찍을 화면을 열어 주세요","가장자리 「찍기」 단추를 누르거나, 이 알림을 내려 「이 화면 찍기」를 누르세요"))) { fail("화면 찍기를 시작하지 못했어요"); return START_NOT_STICKY; } }
    if(proj==null){
      int rc=i.getIntExtra("rc",0);
      Intent data=parcel(i);
      if(rc==0||data==null){ fail("허용 정보를 받지 못했어요"); return START_NOT_STICKY; }
      try{
        MediaProjectionManager mm=getSystemService(MediaProjectionManager.class);
        proj=mm==null?null:mm.getMediaProjection(rc,data);
      }catch(Exception e){ proj=null; }
      if(proj==null){ fail("화면 찍기 허용이 곧 만료되었어요. 다시 시도해 주세요"); return START_NOT_STICKY; }
      try{ proj.registerCallback(cb,h); }catch(Exception e){}
      showBubble();
    }
    h.removeCallbacks(timeout); h.postDelayed(timeout,WAIT_MS);
    return START_STICKY;
  }

  @SuppressWarnings("deprecation")
  private Intent parcel(Intent i){
    try{
      if(Build.VERSION.SDK_INT>=33) return i.getParcelableExtra("data",Intent.class);
      return i.getParcelableExtra("data");
    }catch(Exception e){ return null; }
  }

  private boolean fg(Notification n){
    try{
      if(Build.VERSION.SDK_INT>=29) startForeground(N,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
      else startForeground(N,n);
      startedFg=true; return true;
    }catch(Exception e){ return false; }
  }

  private void showBubble(){
    hideBubble();
    try{
      bubble=new ShareShotBubble(this,new ShareShotBubble.Listener(){
        public void onShot(){ h.removeCallbacks(timeout); beginShot(); }
        public void onCancel(){ cancel(); }
      });
      if(!bubble.show()) bubble=null;
    }catch(Exception e){ bubble=null; }
  }
  private void hideBubble(){
    try{ if(bubble!=null) bubble.hide(); }catch(Exception e){}
    bubble=null;
  }

  private void beginShot(){
    if(shooting) return;
    if(proj==null){ fail("화면 찍기가 이미 끝났어요. 다시 시작해 주세요"); return; }
    shooting=true;
    hideBubble(); // 단추 자체가 사진에 안 남게
    try{ if(startedFg) fg(waitNotif("화면을 찍는 중","잠시만 기다려 주세요")); }catch(Exception e){}
    // 가장자리 단추·알림이 화면을 가리지 않게 잠깐 기다림
    h.postDelayed(this::openDisplay,350);
  }

  @SuppressWarnings("deprecation")
  private void openDisplay(){
    if(proj==null){ fail("화면 찍기가 이미 끝났어요. 다시 시작해 주세요"); return; }
    try{
      int[] sz=screen();
      int w=sz[0],hh=sz[1],dpi=sz[2];
      if(w<=0||hh<=0){ fail("화면 크기를 읽지 못했어요"); return; }
      reader=ImageReader.newInstance(w,hh,PixelFormat.RGBA_8888,2);
      final int[] seen={0};
      reader.setOnImageAvailableListener(r->{
        Image img=null;
        try{
          img=r.acquireLatestImage();
          if(img==null) return;
          seen[0]++;
          // 첫 장은 검게 나오는 경우가 있어 한 장 더 받음 (너무 기다리지 않게 첫 장도 쓰되, 검으면 다음 장)
          Bitmap bmp=fromImage(img,w,hh);
          img.close(); img=null;
          if(bmp==null) return;
          boolean black=ShareLogic.isSecureBlack(bmp);
          if(black&&seen[0]<3){ bmp.recycle(); return; }
          finishShot(bmp,black);
        }catch(Exception e){
          if(img!=null) try{ img.close(); }catch(Exception x){}
        }
      },h);
      vd=proj.createVirtualDisplay("nv-share",w,hh,dpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,h);
      h.postDelayed(()->{
        if(shooting) fail("화면을 찍지 못했어요. 다시 시도해 주세요");
      },2500);
    }catch(Exception e){ fail("화면을 찍지 못했어요. 다시 시도해 주세요"); }
  }

  @SuppressWarnings("deprecation")
  private int[] screen(){
    WindowManager wm=getSystemService(WindowManager.class);
    if(wm==null) return new int[]{0,0,0};
    if(Build.VERSION.SDK_INT>=30){
      android.graphics.Rect b=wm.getMaximumWindowMetrics().getBounds();
      int dpi=getResources().getDisplayMetrics().densityDpi;
      return new int[]{b.width(),b.height(),dpi};
    }
    DisplayMetrics dm=new DisplayMetrics();
    wm.getDefaultDisplay().getRealMetrics(dm);
    return new int[]{dm.widthPixels,dm.heightPixels,dm.densityDpi};
  }

  private Bitmap fromImage(Image img,int w,int h){
    Image.Plane pl=img.getPlanes()[0];
    ByteBuffer buf=pl.getBuffer();
    int ps=pl.getPixelStride(),rs=pl.getRowStride();
    int pad=rs-ps*w;
    Bitmap raw=Bitmap.createBitmap(w+ (ps==0?0:pad/ps),h,Bitmap.Config.ARGB_8888);
    raw.copyPixelsFromBuffer(buf);
    Bitmap bmp=(raw.getWidth()!=w||raw.getHeight()!=h)?Bitmap.createBitmap(raw,0,0,w,h):raw;
    if(bmp!=raw) raw.recycle();
    return ShareLogic.downscale(bmp,1080);
  }

  private void finishShot(Bitmap bmp,boolean black){
    if(!shooting){ if(bmp!=null) bmp.recycle(); return; }
    shooting=false;
    h.removeCallbacksAndMessages(null);
    SharePhotoProvider.wipeOld(this);
    boolean ok=false;
    if(!black&&bmp!=null) ok=ShareLogic.savePng(bmp,SharePhotoProvider.file(this));
    if(bmp!=null&&!bmp.isRecycled()) bmp.recycle();
    releaseProj();
    try{
      Intent ed=new Intent(this,ShareEditActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
      if(black||!ok) ed.putExtra("secure",true);
      else ed.putExtra("fromCapture",true);
      startActivity(ed);
    }catch(Exception e){}
    stopSelf();
  }

  private void fail(String msg){
    shooting=false;
    h.removeCallbacksAndMessages(null);
    releaseProj();
    try{ Toast(msg); }catch(Exception e){}
    CallActivity.setShareBusy(false);
    stopSelf();
  }
  private void cancel(){
    shooting=false;
    h.removeCallbacksAndMessages(null);
    releaseProj();
    CallActivity.setShareBusy(false);
    stopSelf();
  }
  private void Toast(String s){ android.widget.Toast.makeText(this,s,android.widget.Toast.LENGTH_LONG).show(); }

  private final Runnable timeout=()->fail("시간이 지나 화면 찍기를 끝냈어요. 다시 눌러 주세요");

  private void releaseProj(){
    hideBubble();
    try{ if(reader!=null){ reader.setOnImageAvailableListener(null,null); reader.close(); } }catch(Exception e){}
    reader=null;
    try{ if(vd!=null) vd.release(); }catch(Exception e){}
    vd=null;
    try{ if(proj!=null){ proj.unregisterCallback(cb); proj.stop(); } }catch(Exception e){}
    proj=null;
    try{ stopForeground(true); }catch(Exception e){}
    NotificationManager nm=getSystemService(NotificationManager.class); if(nm!=null) nm.cancel(N);
  }
  private void teardown(boolean fromUser){ if(proj!=null) cancel(); }

  private Notification waitNotif(String title,String text){
    PendingIntent shot=PendingIntent.getService(this,1,new Intent(this,ShareCaptureService.class).setAction(ACT_SHOT),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    PendingIntent cancel=PendingIntent.getService(this,2,new Intent(this,ShareCaptureService.class).setAction(ACT_CANCEL),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder b=new Notification.Builder(this,Nv.CH_SHARE)
      .setSmallIcon(R.drawable.ic_share)
      .setContentTitle(title).setContentText(text)
      .setStyle(new Notification.BigTextStyle().bigText(text))
      .setOngoing(true).setOnlyAlertOnce(true)
      .setColor(ShareUi.A2)
      .setContentIntent(shot)
      .setCategory(Notification.CATEGORY_SERVICE)
      .addAction(new Notification.Action.Builder(null,"이 화면 찍기",shot).build())
      .addAction(new Notification.Action.Builder(null,"취소",cancel).build());
    if(Build.VERSION.SDK_INT>=31) try{ b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE); }catch(Exception e){}
    return b.build();
  }

  @Override public IBinder onBind(Intent i){ return null; }
  @Override public void onDestroy(){
    h.removeCallbacksAndMessages(null);
    if(proj!=null){ releaseProj(); CallActivity.setShareBusy(false); }
    super.onDestroy();
  }
}
