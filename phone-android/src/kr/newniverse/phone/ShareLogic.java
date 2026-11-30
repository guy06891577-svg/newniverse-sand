package kr.newniverse.phone;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.util.List;

/** v7 화면 보내기: 보안 화면 판별 · 그림 도구 · 공유 인텐트. 서버·접근성 없음 */
final class ShareLogic {
  static final String SMS_PKG="kr.newniverse.sms";
  static final String SMS_ACT="kr.newniverse.sms.MainActivity";
  static final String MIME="image/png";
  static final String DISPLAY="화면.png";

  /** FLAG_SECURE 화면은 거의 검다. 샘플의 97% 이상이 매우 어두우면 보안 화면으로 본다 */
  static boolean isSecureBlack(Bitmap b){
    if(b==null||b.getWidth()<2||b.getHeight()<2) return true;
    int w=b.getWidth(),h=b.getHeight();
    int stepX=Math.max(1,w/48),stepY=Math.max(1,h/48);
    int samples=0,dark=0; long lum=0;
    for(int y=0;y<h;y+=stepY) for(int x=0;x<w;x+=stepX){
      int c=b.getPixel(x,y);
      int l=((c>>16)&255)+((c>>8)&255)+(c&255);
      samples++; lum+=l; if(l<30) dark++;
    }
    return samples>0 && dark*100>=samples*97 && lum<samples*40L;
  }

  static Bitmap downscale(Bitmap b,int maxSide){
    if(b==null) return null;
    int s=Math.max(b.getWidth(),b.getHeight());
    if(s<=maxSide) return b;
    float k=maxSide/(float)s;
    Bitmap n=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*k)),Math.max(1,Math.round(b.getHeight()*k)),true);
    if(n!=b&&!b.isRecycled()) b.recycle();
    return n;
  }

  static Bitmap mutableCopy(Bitmap b){
    if(b==null) return null;
    Bitmap n=b.copy(Bitmap.Config.ARGB_8888,true);
    return n==null?b:n;
  }

  static boolean savePng(Bitmap b,File f){
    if(b==null||f==null) return false;
    try{
      File p=f.getParentFile(); if(p!=null) p.mkdirs();
      try(FileOutputStream o=new FileOutputStream(f)){ if(!b.compress(Bitmap.CompressFormat.PNG,100,o)) return false; o.flush(); }
      return f.length()>0;
    }catch(Exception e){ return false; }
  }

  static void drawArrow(Canvas c,float x0,float y0,float x1,float y1,float stroke,int color){
    Paint p=strokePaint(stroke,color);
    c.drawLine(x0,y0,x1,y1,p);
    double a=Math.atan2(y1-y0,x1-x0);
    float L=Math.max(stroke*3.2f,18f);
    Path h=new Path();
    h.moveTo(x1,y1);
    h.lineTo((float)(x1-L*Math.cos(a-0.45)),(float)(y1-L*Math.sin(a-0.45)));
    h.lineTo((float)(x1-L*0.55*Math.cos(a)),(float)(y1-L*0.55*Math.sin(a)));
    h.lineTo((float)(x1-L*Math.cos(a+0.45)),(float)(y1-L*Math.sin(a+0.45)));
    h.close();
    Paint f=new Paint(Paint.ANTI_ALIAS_FLAG); f.setColor(color); f.setStyle(Paint.Style.FILL);
    c.drawPath(h,f);
  }

  static void drawCircle(Canvas c,RectF r,float stroke,int color){
    if(r==null||r.width()<2||r.height()<2) return;
    c.drawOval(r,strokePaint(stroke,color));
  }

  static Paint strokePaint(float stroke,int color){
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(stroke); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); return p;
  }

  /** 영역만 작게 줄였다가 다시 키워 흐리게(비밀번호·계좌 가리기). 원본은 그대로 두고 새 비트맵에 그림 */
  static void blurRect(Bitmap src,Rect r){
    if(src==null||r==null) return;
    Rect b=new Rect(0,0,src.getWidth(),src.getHeight());
    if(!r.intersect(b)||r.width()<2||r.height()<2) return;
    try{
      Bitmap piece=Bitmap.createBitmap(src,r.left,r.top,r.width(),r.height());
      int factor=Math.max(8,Math.min(r.width(),r.height())/14);
      int sw=Math.max(1,r.width()/factor),sh=Math.max(1,r.height()/factor);
      Bitmap small=Bitmap.createScaledBitmap(piece,sw,sh,true);
      Bitmap blurred=Bitmap.createScaledBitmap(small,r.width(),r.height(),true);
      Canvas c=new Canvas(src); c.drawBitmap(blurred,r.left,r.top,null);
      piece.recycle(); if(small!=piece) small.recycle(); if(blurred!=small) blurred.recycle();
    }catch(Exception e){}
  }

  static float strokeFor(Bitmap b){ if(b==null) return 10f; return Math.max(8f,Math.min(b.getWidth(),b.getHeight())/72f); }

  static boolean smsHandlesImage(Context c){
    try{
      Intent i=new Intent(Intent.ACTION_SEND).setType(MIME).setPackage(SMS_PKG);
      List<ResolveInfo> list=c.getPackageManager().queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY);
      return list!=null&&!list.isEmpty();
    }catch(Exception e){ return false; }
  }

  /** ACTION_SEND image/png + chooser. 뉴니버스 문자가 사진 공유를 받으면 맨 앞 추천으로 둠 */
  static Intent chooser(Context c,Uri uri){
    Intent send=new Intent(Intent.ACTION_SEND);
    send.setType(MIME);
    send.putExtra(Intent.EXTRA_STREAM,uri);
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    send.setClipData(ClipData.newUri(c.getContentResolver(),DISPLAY,uri));
    grantAll(c,send,uri);
    Intent ch=Intent.createChooser(send,"사진 보내기");
    ch.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    ch.setClipData(ClipData.newUri(c.getContentResolver(),DISPLAY,uri));
    if(smsHandlesImage(c)){
      try{
        Intent sms=new Intent(Intent.ACTION_SEND);
        sms.setClassName(SMS_PKG,SMS_ACT);
        sms.setType(MIME);
        sms.putExtra(Intent.EXTRA_STREAM,uri);
        sms.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        sms.setClipData(ClipData.newUri(c.getContentResolver(),DISPLAY,uri));
        c.grantUriPermission(SMS_PKG,uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ch.putExtra(Intent.EXTRA_INITIAL_INTENTS,new android.os.Parcelable[]{sms});
      }catch(Exception e){}
    }
    return ch;
  }

  static void grantAll(Context c,Intent i,Uri u){
    try{
      List<ResolveInfo> list=c.getPackageManager().queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY);
      if(list==null) return;
      for(ResolveInfo ri:list){
        if(ri.activityInfo==null||ri.activityInfo.packageName==null) continue;
        c.grantUriPermission(ri.activityInfo.packageName,u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
      }
    }catch(Exception e){}
  }
}
