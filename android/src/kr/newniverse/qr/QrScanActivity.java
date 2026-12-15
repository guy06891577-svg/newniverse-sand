package kr.newniverse.qr;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.Settings;
import android.util.Size;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 런처 v60 QR 읽기 화면: 뒤 카메라를 켜고 보이는 QR 코드를 앱 안 ML Kit 모델로 읽어요(폰 안에서만, 사진 저장 없음).
 * 읽으면 결과 화면(QrResultActivity)으로 넘어가고, 아무것도 저절로 열지 않아요.
 * 카메라 허락: 처음 열 때 물어봐요. 거절하면 안내와 「다시 묻기」/「설정 열기」.
 */
public class QrScanActivity extends Activity {
  static final int RQ_CAM=61, RQ_RESULT=62;
  float d;
  TextureView tv; Overlay overlay; TextView hint; TextView torchBtn;
  LinearLayout permBox; TextView permMsg, permBtn;
  HandlerThread bg; Handler bh;
  CameraDevice cam; CameraCaptureSession session; ImageReader reader; String camId; int sensorOri=90; boolean flash=false, torchOn=false;
  volatile boolean busy=false, found=false, resumed=false;
  int previewW, previewH;

  int dp(float v){ return Math.round(v*d); }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    d=getResources().getDisplayMetrics().density;
    Window w=getWindow(); w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    w.setStatusBarColor(Color.BLACK); w.setNavigationBarColor(Color.BLACK);
    FrameLayout root=new FrameLayout(this); root.setBackgroundColor(0xFF07061A);
    tv=new TextureView(this); root.addView(tv,new FrameLayout.LayoutParams(-1,-1));
    overlay=new Overlay(); root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));

    // 위: 닫기 + 제목 + 손전등
    LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(Gravity.CENTER_VERTICAL);
    TextView close=pill("닫기"); close.setOnClickListener(v->finish()); top.addView(close);
    TextView title=new TextView(this); title.setText("QR 읽기"); title.setTextColor(Color.WHITE); title.setTextSize(20); title.setTypeface(Typeface.DEFAULT_BOLD);
    title.setGravity(Gravity.CENTER); top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
    torchBtn=pill("손전등"); torchBtn.setVisibility(View.INVISIBLE); torchBtn.setOnClickListener(v->toggleTorch()); top.addView(torchBtn);
    FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2); tp.leftMargin=dp(14); tp.rightMargin=dp(14); tp.topMargin=dp(12);
    root.addView(top,tp); topBar=top;

    hint=new TextView(this); hint.setText("QR 코드를 네모 안에 비춰 주세요"); hint.setTextColor(Color.WHITE); hint.setTextSize(16); hint.setTypeface(Typeface.DEFAULT_BOLD);
    hint.setGravity(Gravity.CENTER); hint.setPadding(dp(18),dp(12),dp(18),dp(12));
    GradientDrawable hg=new GradientDrawable(); hg.setColor(0xB30B0A24); hg.setCornerRadius(dp(20)); hg.setStroke(dp(1),0x558F9BFF); hint.setBackground(hg);
    FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL); hp.bottomMargin=dp(56);
    root.addView(hint,hp); hintBar=hint;

    // 허락 안내
    permBox=new LinearLayout(this); permBox.setOrientation(LinearLayout.VERTICAL); permBox.setGravity(Gravity.CENTER_HORIZONTAL);
    GradientDrawable pg=new GradientDrawable(); pg.setColor(0xF2141230); pg.setCornerRadius(dp(24)); pg.setStroke(dp(1),0x338F9BFF); permBox.setBackground(pg);
    permBox.setPadding(dp(22),dp(22),dp(22),dp(20));
    TextView pt=new TextView(this); pt.setText("카메라 허락이 필요해요"); pt.setTextColor(0xFFF5F3FF); pt.setTextSize(19); pt.setTypeface(Typeface.DEFAULT_BOLD); permBox.addView(pt);
    permMsg=new TextView(this); permMsg.setText("QR 코드를 읽으려면 카메라를 써야 해요.\n카메라 화면은 QR을 읽을 때만 쓰고, 사진이나 영상은 저장하지 않아요.");
    permMsg.setTextColor(0xFFD4D0F0); permMsg.setTextSize(15.5f); permMsg.setGravity(Gravity.CENTER); permMsg.setPadding(0,dp(10),0,dp(16)); permBox.addView(permMsg);
    permBtn=pill("카메라 허락하기"); permBtn.setBackground(accent()); permBtn.setTextColor(0xFF0A0820);
    permBtn.setOnClickListener(v->{ if(blocked()) openSettings(); else askPerm(); }); permBox.addView(permBtn);
    TextView pc=pill("닫기"); pc.setOnClickListener(v->finish()); LinearLayout.LayoutParams pcl=new LinearLayout.LayoutParams(-2,-2); pcl.topMargin=dp(10); permBox.addView(pc,pcl);
    FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER); pp.leftMargin=dp(24); pp.rightMargin=dp(24);
    root.addView(permBox,pp); permBox.setVisibility(View.GONE);

    root.setOnApplyWindowInsetsListener((v,ins)->{
      int t,bt;
      if(android.os.Build.VERSION.SDK_INT>=30){ android.graphics.Insets i=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()); t=i.top; bt=i.bottom; }
      else { t=ins.getSystemWindowInsetTop(); bt=ins.getSystemWindowInsetBottom(); }
      ((FrameLayout.LayoutParams)topBar.getLayoutParams()).topMargin=t+dp(10); topBar.requestLayout();
      ((FrameLayout.LayoutParams)hintBar.getLayoutParams()).bottomMargin=bt+dp(48); hintBar.requestLayout();
      return ins; });
    setContentView(root);

    tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
      public void onSurfaceTextureAvailable(SurfaceTexture s,int w2,int h2){ if(hasPerm()) openCam(); }
      public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w2,int h2){}
      public boolean onSurfaceTextureDestroyed(SurfaceTexture s){ return true; }
      public void onSurfaceTextureUpdated(SurfaceTexture s){}
    });
  }
  View topBar, hintBar;

  TextView pill(String s){
    TextView t=new TextView(this); t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(15.5f); t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setGravity(Gravity.CENTER); t.setPadding(dp(18),dp(10),dp(18),dp(10)); t.setMinHeight(dp(44));
    GradientDrawable g=new GradientDrawable(); g.setColor(0x99141230); g.setCornerRadius(dp(22)); g.setStroke(dp(1),0x55FFFFFF); t.setBackground(g);
    t.setClickable(true); return t;
  }
  GradientDrawable accent(){ GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF6FD3FF,0xFF8F6BFF}); g.setCornerRadius(dp(22)); return g; }

  boolean hasPerm(){ return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED; }
  boolean blocked(){ boolean asked=getSharedPreferences("nvqr",MODE_PRIVATE).getBoolean("asked",false); return asked&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA); }
  void askPerm(){ getSharedPreferences("nvqr",MODE_PRIVATE).edit().putBoolean("asked",true).apply(); requestPermissions(new String[]{Manifest.permission.CAMERA},RQ_CAM); }

  void openSettings(){ try{ startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))); }catch(Exception e){} }

  void showPerm(boolean show){
    permBox.setVisibility(show?View.VISIBLE:View.GONE);
    if(show){
      boolean bl=blocked();
      permMsg.setText(bl?"카메라 허락이 꺼져 있어요.\n설정 › 권한 › 카메라를 허용한 뒤 다시 열어 주세요.":"QR 코드를 읽으려면 카메라를 써야 해요.\n카메라 화면은 QR을 읽을 때만 쓰고, 사진이나 영상은 저장하지 않아요.");
      permBtn.setText(bl?"설정 열기":"카메라 허락하기");
    }
  }

  @Override protected void onResume(){
    super.onResume(); resumed=true;
    startBg();
    if(!hasPerm()){
      boolean asked=getSharedPreferences("nvqr",MODE_PRIVATE).getBoolean("asked",false);
      if(!asked) askPerm(); else showPerm(true);
      return;
    }
    showPerm(false);
    if(tv.isAvailable()) openCam();
  }
  @Override protected void onPause(){ resumed=false; closeCam(); stopBg(); super.onPause(); }

  @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){
    if(req!=RQ_CAM) return;
    if(hasPerm()){ showPerm(false); if(tv.isAvailable()) openCam(); }
    else showPerm(true);
  }

  void startBg(){ if(bg==null){ bg=new HandlerThread("nv-qr"); bg.start(); bh=new Handler(bg.getLooper()); } }
  void stopBg(){ if(bg!=null){ bg.quitSafely(); bg=null; bh=null; } }

  synchronized void openCam(){
    if(cam!=null||!hasPerm()||bh==null) return;
    try{
      CameraManager cm=(CameraManager)getSystemService(CAMERA_SERVICE);
      camId=null;
      for(String id:cm.getCameraIdList()){
        Integer f=cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
        if(f!=null&&f==CameraCharacteristics.LENS_FACING_BACK){ camId=id; break; }
      }
      if(camId==null&&cm.getCameraIdList().length>0) camId=cm.getCameraIdList()[0];
      if(camId==null){ fail("이 기기에는 카메라가 없어요"); return; }
      CameraCharacteristics ch=cm.getCameraCharacteristics(camId);
      Integer so=ch.get(CameraCharacteristics.SENSOR_ORIENTATION); sensorOri=so==null?90:so;
      Boolean fa=ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE); flash=fa!=null&&fa;
      runOnUiThread(()->torchBtn.setVisibility(flash?View.VISIBLE:View.INVISIBLE));
      Size sz=pickSize(ch);
      reader=ImageReader.newInstance(sz.getWidth(),sz.getHeight(),ImageFormat.YUV_420_888,3);
      reader.setOnImageAvailableListener(this::onImage,bh);
      previewW=sz.getWidth(); previewH=sz.getHeight();
      cm.openCamera(camId,new CameraDevice.StateCallback(){
        @Override public void onOpened(CameraDevice c){ cam=c; startSession(); }
        @Override public void onDisconnected(CameraDevice c){ c.close(); cam=null; }
        @Override public void onError(CameraDevice c,int e){ c.close(); cam=null; fail("카메라를 열지 못했어요"); }
      },bh);
    }catch(SecurityException e){ showPermUi(); }
    catch(Exception e){ fail("카메라를 열지 못했어요"); }
  }
  void showPermUi(){ runOnUiThread(()->showPerm(true)); }
  void fail(String m){ runOnUiThread(()->{ hint.setText(m); }); }

  Size pickSize(CameraCharacteristics ch){
    StreamConfigurationMap m=ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
    Size[] all=m==null?null:m.getOutputSizes(ImageFormat.YUV_420_888);
    if(all==null||all.length==0) return new Size(1280,720);
    Size best=null;
    for(Size s:all){ int big=Math.max(s.getWidth(),s.getHeight()); if(big<=1920&&big>=960){ if(best==null||big>Math.max(best.getWidth(),best.getHeight())) best=s; } }
    if(best==null){ best=all[0]; for(Size s:all) if(Math.max(s.getWidth(),s.getHeight())<Math.max(best.getWidth(),best.getHeight())) best=s; }
    return best;
  }

  void startSession(){
    try{
      SurfaceTexture st=tv.getSurfaceTexture(); if(st==null||cam==null) return;
      // 미리보기 비율 맞추기: 화면은 세로, 카메라 버퍼는 가로
      runOnUiThread(this::fitPreview);
      st.setDefaultBufferSize(previewW,previewH);
      Surface ps=new Surface(st);
      final CaptureRequest.Builder rb=cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
      rb.addTarget(ps); rb.addTarget(reader.getSurface());
      rb.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
      if(torchOn) rb.set(CaptureRequest.FLASH_MODE,CaptureRequest.FLASH_MODE_TORCH);
      cam.createCaptureSession(Arrays.asList(ps,reader.getSurface()),new CameraCaptureSession.StateCallback(){
        @Override public void onConfigured(CameraCaptureSession s){ session=s; req=rb; try{ s.setRepeatingRequest(rb.build(),null,bh); }catch(Exception e){} }
        @Override public void onConfigureFailed(CameraCaptureSession s){ fail("카메라를 준비하지 못했어요"); }
      },bh);
    }catch(Exception e){ fail("카메라를 준비하지 못했어요"); }
  }
  CaptureRequest.Builder req;

  void fitPreview(){
    int vw=tv.getWidth(), vh=tv.getHeight(); if(vw==0||vh==0) return;
    // 센서가 90/270도면 버퍼 가로·세로가 화면과 바뀜
    boolean swap=sensorOri==90||sensorOri==270;
    float bw=swap?previewH:previewW, bh2=swap?previewW:previewH;
    float scale=Math.max(vw/bw, vh/bh2);
    float sw=bw*scale, sh=bh2*scale;
    android.graphics.Matrix m=new android.graphics.Matrix();
    m.setScale(sw/vw, sh/vh, vw/2f, vh/2f);
    tv.setTransform(m);
  }

  void toggleTorch(){
    torchOn=!torchOn;
    try{ if(session!=null&&req!=null){ req.set(CaptureRequest.FLASH_MODE,torchOn?CaptureRequest.FLASH_MODE_TORCH:CaptureRequest.FLASH_MODE_OFF); session.setRepeatingRequest(req.build(),null,bh); } }catch(Exception e){}
    torchBtn.setText(torchOn?"손전등 끄기":"손전등");
  }

  int rotation(){
    int dr=getWindowManager().getDefaultDisplay().getRotation();
    int deg=dr==Surface.ROTATION_90?90:dr==Surface.ROTATION_180?180:dr==Surface.ROTATION_270?270:0;
    return (sensorOri-deg+360)%360;
  }

  void onImage(ImageReader r){
    Image img=null;
    try{
      img=r.acquireLatestImage();
      if(img==null) return;
      if(busy||found){ img.close(); return; }
      busy=true;
      final Image im=img;
      QrRead.fromImage(this,im,rotation()).addOnCompleteListener(t->{
        try{ im.close(); }catch(Exception e){}
        busy=false;
        if(!t.isSuccessful()||found) return;
        List<String> got=t.getResult();
        if(got!=null&&!got.isEmpty()){ found=true; final ArrayList<String> list=new ArrayList<>(got); runOnUiThread(()->showResult(list)); }
      });
    }catch(Exception e){ if(img!=null) try{ img.close(); }catch(Exception e2){} busy=false; }
  }

  void showResult(ArrayList<String> list){
    try{ android.os.Vibrator v=(android.os.Vibrator)getSystemService(VIBRATOR_SERVICE); if(v!=null) v.vibrate(android.os.VibrationEffect.createOneShot(40,android.os.VibrationEffect.DEFAULT_AMPLITUDE)); }catch(Exception e){}
    Intent i=new Intent(this,QrResultActivity.class);
    i.putExtra(QrResultActivity.EXTRA_RAWS,QrRead.jsonArray(list));
    i.putExtra(QrResultActivity.EXTRA_AGAIN,1);
    i.putExtra(QrResultActivity.EXTRA_SRC,"camera");
    closeCam();
    startActivityForResult(i,RQ_RESULT);
  }

  @Override protected void onActivityResult(int req,int res,Intent data){
    super.onActivityResult(req,res,data);
    if(req==RQ_RESULT){
      if(res==QrResultActivity.RESULT_AGAIN){ found=false; if(resumed&&hasPerm()&&tv.isAvailable()) openCam(); }
      else finish();
    }
  }

  synchronized void closeCam(){
    try{ if(session!=null) session.close(); }catch(Exception e){} session=null;
    try{ if(cam!=null) cam.close(); }catch(Exception e){} cam=null;
    try{ if(reader!=null) reader.close(); }catch(Exception e){} reader=null;
    torchOn=false;
  }

  /** 가운데 네모 테두리(하늘→보라 선)와 바깥 어둡게 */
  class Overlay extends View {
    final Paint dim=new Paint(), line=new Paint(Paint.ANTI_ALIAS_FLAG);
    Overlay(){ super(QrScanActivity.this); dim.setColor(0x66000000); line.setStyle(Paint.Style.STROKE); line.setStrokeWidth(dp(4)); line.setStrokeCap(Paint.Cap.ROUND); }
    @Override protected void onDraw(Canvas c){
      int w=getWidth(), h=getHeight(); float side=Math.min(w,h)*0.68f;
      float l=(w-side)/2, t=(h-side)/2-dp(10), r=l+side, b=t+side;
      c.drawRect(0,0,w,t,dim); c.drawRect(0,b,w,h,dim); c.drawRect(0,t,l,b,dim); c.drawRect(r,t,w,b,dim);
      line.setShader(new LinearGradient(l,t,r,b,0xFF6FD3FF,0xFF8F6BFF,Shader.TileMode.CLAMP));
      float k=side*0.16f, rad=dp(18);
      // 네 모서리 선
      c.drawArc(new RectF(l,t,l+2*rad,t+2*rad),180,90,false,line); c.drawLine(l+rad,t,l+k,t,line); c.drawLine(l,t+rad,l,t+k,line);
      c.drawArc(new RectF(r-2*rad,t,r,t+2*rad),270,90,false,line); c.drawLine(r-k,t,r-rad,t,line); c.drawLine(r,t+rad,r,t+k,line);
      c.drawArc(new RectF(l,b-2*rad,l+2*rad,b),90,90,false,line); c.drawLine(l+rad,b,l+k,b,line); c.drawLine(l,b-k,l,b-rad,line);
      c.drawArc(new RectF(r-2*rad,b-2*rad,r,b),0,90,false,line); c.drawLine(r-k,b,r-rad,b,line); c.drawLine(r,b-k,r,b-rad,line);
    }
  }
}
