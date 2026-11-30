package kr.newniverse.phone;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.*;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 화면 찍기 허용 직후, 다른 앱 위 가장자리에 「찍기」 단추를 띄움. SYSTEM_ALERT_WINDOW 가 있을 때만. */
final class ShareShotBubble {
  interface Listener{ void onShot(); void onCancel(); }

  final Context c;
  final WindowManager wm;
  final Listener lis;
  View root;
  WindowManager.LayoutParams lp;
  boolean shown;
  float downY, startY; boolean moved;

  ShareShotBubble(Context c,Listener lis){
    this.c=c.getApplicationContext();
    this.wm=this.c.getSystemService(WindowManager.class);
    this.lis=lis;
  }

  static boolean canShow(Context c){
    try{ return Build.VERSION.SDK_INT<23||Settings.canDrawOverlays(c); }catch(Exception e){ return false; }
  }

  boolean show(){
    if(shown) return true;
    if(wm==null||!canShow(c)) return false;
    try{
      int w=ShareUi.dp(c,88), gap=ShareUi.dp(c,8);
      int y=Math.max(ShareUi.dp(c,96), Math.round(c.getResources().getDisplayMetrics().heightPixels*0.28f));
      lp=new WindowManager.LayoutParams(
        w, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
          |WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
          |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
          |WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        PixelFormat.TRANSLUCENT);
      lp.gravity=Gravity.TOP|Gravity.END;
      lp.x=gap; lp.y=y;
      if(Build.VERSION.SDK_INT>=28) lp.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
      root=build();
      wm.addView(root,lp);
      shown=true;
      return true;
    }catch(Exception e){ hide(); return false; }
  }

  void hide(){
    shown=false;
    try{ if(root!=null&&wm!=null) wm.removeView(root); }catch(Exception e){}
    root=null;
  }

  private View build(){
    LinearLayout col=new LinearLayout(c);
    col.setOrientation(LinearLayout.VERTICAL);
    col.setGravity(Gravity.CENTER_HORIZONTAL);
    col.setPadding(ShareUi.dp(c,4),0,ShareUi.dp(c,4),0);

    TextView shot=new TextView(c);
    shot.setText("찍기");
    shot.setTextColor(ShareUi.ON_ACC);
    shot.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
    shot.setTextSize(TypedValue.COMPLEX_UNIT_SP,20);
    shot.setGravity(Gravity.CENTER);
    int sz=ShareUi.dp(c,76);
    shot.setMinWidth(sz); shot.setMinHeight(sz);
    shot.setBackground(ShareUi.accBg(sz/2f));
    shot.setContentDescription("이 화면 찍기");
    shot.setOnTouchListener((v,e)->handle(e,true));

    TextView cancel=new TextView(c);
    cancel.setText("취소");
    cancel.setTextColor(ShareUi.FG);
    cancel.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
    cancel.setTextSize(TypedValue.COMPLEX_UNIT_SP,14);
    cancel.setGravity(Gravity.CENTER);
    int ch=ShareUi.dp(c,40);
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ch);
    cp.topMargin=ShareUi.dp(c,8);
    cancel.setBackground(ShareUi.glass2Bg(ShareUi.dp(c,16)));
    cancel.setOnClickListener(v->{ if(lis!=null) lis.onCancel(); });

    col.addView(shot,sz,sz);
    col.addView(cancel,cp);
    return col;
  }

  private boolean handle(MotionEvent e,boolean shot){
    int act=e.getActionMasked();
    if(act==MotionEvent.ACTION_DOWN){
      downY=e.getRawY(); startY=lp==null?0:lp.y; moved=false; return true;
    }
    if(act==MotionEvent.ACTION_MOVE){
      if(lp==null||wm==null||root==null) return true;
      float dy=e.getRawY()-downY;
      if(Math.abs(dy)>ShareUi.dp(c,8)) moved=true;
      if(moved){
        int max=c.getResources().getDisplayMetrics().heightPixels-ShareUi.dp(c,160);
        lp.y=Math.max(ShareUi.dp(c,24), Math.min(max, Math.round(startY+dy)));
        try{ wm.updateViewLayout(root,lp); }catch(Exception x){}
      }
      return true;
    }
    if(act==MotionEvent.ACTION_UP){
      if(!moved && shot && lis!=null) lis.onShot();
      return true;
    }
    return false;
  }
}
