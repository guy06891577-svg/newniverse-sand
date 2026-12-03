package kr.newniverse.gallery;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.VideoView;
import android.window.OnBackInvokedDispatcher;

/** 동영상 재생(시스템 MediaPlayer). 뒤로 가기 또는 왼쪽 위 단추로 닫아요. */
public class VideoActivity extends Activity {
  VideoView vv; TextView msg, close, other; FrameLayout root;
  int pos=0; boolean errored=false;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    float d=getResources().getDisplayMetrics().density;
    root=new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
    vv=new VideoView(this);
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-1); lp.gravity=Gravity.CENTER;
    root.addView(vv,lp);
    close=btn("‹  닫기",d); FrameLayout.LayoutParams cl=new FrameLayout.LayoutParams(-2,(int)(44*d)); cl.gravity=Gravity.TOP|Gravity.START; cl.setMargins((int)(12*d),(int)(8*d),0,0);
    root.addView(close,cl); close.setOnClickListener(v->finish());
    msg=new TextView(this); msg.setTextColor(0xFFF5F3FF); msg.setTextSize(18); msg.setGravity(Gravity.CENTER); msg.setTypeface(Typeface.DEFAULT_BOLD); msg.setVisibility(View.GONE);
    FrameLayout.LayoutParams ml=new FrameLayout.LayoutParams(-2,-2); ml.gravity=Gravity.CENTER; root.addView(msg,ml);
    other=btn("다른 앱으로 열기",d); other.setVisibility(View.GONE);
    FrameLayout.LayoutParams ol=new FrameLayout.LayoutParams(-2,(int)(48*d)); ol.gravity=Gravity.CENTER; ol.topMargin=(int)(80*d); root.addView(other,ol);
    setContentView(root);
    root.setOnApplyWindowInsetsListener((v,wi)->{
      android.graphics.Insets in=wi.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
      FrameLayout.LayoutParams c2=(FrameLayout.LayoutParams)close.getLayoutParams(); c2.topMargin=in.top+(int)(8*d); c2.leftMargin=in.left+(int)(12*d); close.setLayoutParams(c2);
      vv.setPadding(in.left,0,in.right,in.bottom);
      return WindowInsets.CONSUMED;
    });
    getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::finish);

    Uri u=getIntent()==null?null:getIntent().getData();
    if(u==null){ finish(); return; }
    MediaController mc=new MediaController(this); mc.setAnchorView(vv); vv.setMediaController(mc);
    vv.setOnPreparedListener(mp->{ mp.setLooping(false); if(pos>0) vv.seekTo(pos); vv.start(); });
    vv.setOnErrorListener((mp,what,extra)->{
      errored=true; vv.setVisibility(View.INVISIBLE);
      msg.setText("이 동영상은 여기서 재생할 수 없어요"); msg.setVisibility(View.VISIBLE); other.setVisibility(View.VISIBLE);
      other.setOnClickListener(v->openOther(u)); return true; });
    vv.setVideoURI(u);
  }

  TextView btn(String t,float d){
    TextView v=new TextView(this); v.setText(t); v.setTextColor(0xFFF5F3FF); v.setTextSize(16); v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setGravity(Gravity.CENTER); v.setPadding((int)(16*d),0,(int)(18*d),0);
    GradientDrawable g=new GradientDrawable(); g.setColor(0xCC1A1638); g.setStroke((int)d,0x44FFFFFF); g.setCornerRadius(22*d); v.setBackground(g);
    return v;
  }

  /** 우리 앱을 빼고 다른 동영상 앱을 고르게 해요 */
  void openOther(Uri u){
    try{
      Intent i=new Intent(Intent.ACTION_VIEW); i.setDataAndType(u,"video/*"); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      Intent ch=Intent.createChooser(i,"동영상 열기");
      ch.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,new ComponentName[]{new ComponentName(this,VideoActivity.class)});
      startActivity(ch);
    }catch(Exception e){}
  }

  @Override protected void onPause(){ if(vv!=null&&!errored){ pos=vv.getCurrentPosition(); vv.pause(); } super.onPause(); }
  @Override protected void onDestroy(){ if(vv!=null) vv.stopPlayback(); super.onDestroy(); }
}
