package kr.newniverse.phone;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.provider.Settings;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** 화면 찍기 허용 창을 띄우기 전에, 쉬운 한국어로 한 번 설명해 주는 화면 */
public class ShareConsentActivity extends Activity {
  static final int RQ=71;
  boolean asked, leavingToService, openOverlay;
  Switch spk;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    if(b!=null){ openOverlay=b.getBoolean("openOverlay"); asked=b.getBoolean("asked"); }
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    setContentView(build());
  }
  @Override protected void onSaveInstanceState(Bundle b){
    super.onSaveInstanceState(b);
    b.putBoolean("openOverlay",openOverlay); b.putBoolean("asked",asked);
  }

  private View build(){
    int p=ShareUi.dp(this,22);
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(ShareUi.BG);
    root.setPadding(p,ShareUi.dp(this,16)+insetTop(),p,ShareUi.dp(this,16)+insetBot());

    LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.HORIZONTAL); top.setGravity(android.view.Gravity.CENTER_VERTICAL);
    Button back=ShareUi.pill(this,"닫기",false); back.setOnClickListener(v->cancel());
    back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,14);
    int bh=ShareUi.dp(this,44); back.setMinHeight(bh); back.setMinimumHeight(bh);
    TextView brand=ShareUi.text(this,"뉴니버스 전화",13,ShareUi.SUB,true);
    LinearLayout.LayoutParams bpl=new LinearLayout.LayoutParams(ShareUi.dp(this,88),bh);
    top.addView(back,bpl);
    LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    bp.leftMargin=ShareUi.dp(this,8); top.addView(brand,bp);
    root.addView(top);

    TextView title=ShareUi.text(this,"지금 이 화면 함께 보기",26,ShareUi.FG,true);
    title.setPadding(0,ShareUi.dp(this,18),0,ShareUi.dp(this,14));
    root.addView(title);

    ScrollView sc=new ScrollView(this); sc.setFillViewport(true);
    LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
    body.addView(para("지금 보는 화면을 사진 한 장으로 찍어서, 통화 중인 분에게 보낼 수 있어요."));
    body.addView(para("다음 화면에서 「지금 시작」을 눌러 주세요. 동영상으로 녹화하지 않고, 한 장만 찍어요."));
    body.addView(para("허용한 뒤에는 화면 가장자리에 「찍기」 단추가 바로 떠요. 찍을 화면을 연 다음 그 단추를 누르세요. 통화는 끊기지 않아요."));
    body.addView(para("단추를 띄우려면, 한 번만 「다른 앱 위에 표시」를 허용해 주세요. 허용 칸이 꺼져 있으면 앱 정보 › 메뉴 › 제한된 설정 허용을 먼저 해 주세요. 알림을 내려 「이 화면 찍기」를 눌러도 돼요."));
    body.addView(para("은행이나 비밀번호 화면은 보안 때문에 찍히지 않아요. 사진은 이 폰에서만 만들고, 뉴니버스가 밖으로 보내지 않아요. 보낼 앱은 직접 고르세요."));
    sc.addView(body);
    root.addView(sc,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));

    LinearLayout spkRow=new LinearLayout(this);
    spkRow.setOrientation(LinearLayout.HORIZONTAL);
    spkRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
    spkRow.setBackground(ShareUi.glassBg(ShareUi.dp(this,18)));
    spkRow.setPadding(ShareUi.dp(this,16),ShareUi.dp(this,12),ShareUi.dp(this,12),ShareUi.dp(this,12));
    TextView spkL=ShareUi.text(this,"화면을 보는 동안 스피커로 들을게요",15,ShareUi.FG,true);
    spkL.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
    spk=new Switch(this); spk.setChecked(true);
    try{ if(Build.VERSION.SDK_INT>=23){ android.content.res.ColorStateList th=android.content.res.ColorStateList.valueOf(ShareUi.A1); spk.setThumbTintList(th); spk.setTrackTintList(android.content.res.ColorStateList.valueOf(0x666FD3FF)); } }catch(Exception e){}
    spkRow.addView(spkL); spkRow.addView(spk);
    LinearLayout.LayoutParams srp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    srp.topMargin=ShareUi.dp(this,14); srp.bottomMargin=ShareUi.dp(this,16);
    root.addView(spkRow,srp);

    LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
    Button later=ShareUi.pill(this,"다음에",false); later.setOnClickListener(v->cancel());
    Button next=ShareUi.pill(this,"다음으로",true); next.setOnClickListener(v->go());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1); rp.leftMargin=ShareUi.dp(this,10);
    row.addView(later,lp); row.addView(next,rp);
    root.addView(row);
    return root;
  }

  private TextView para(String s){
    TextView t=ShareUi.text(this,s,17,ShareUi.SUB,false);
    t.setLineSpacing(ShareUi.dp(this,5),1f);
    t.setPadding(0,0,0,ShareUi.dp(this,12));
    t.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
    return t;
  }
  private int insetTop(){ try{ return getWindow().getDecorView().getRootWindowInsets()==null?ShareUi.dp(this,24):Math.max(ShareUi.dp(this,12),getWindow().getDecorView().getRootWindowInsets().getSystemWindowInsetTop()); }catch(Exception e){ return ShareUi.dp(this,24); } }
  private int insetBot(){ try{ return getWindow().getDecorView().getRootWindowInsets()==null?ShareUi.dp(this,16):Math.max(ShareUi.dp(this,8),getWindow().getDecorView().getRootWindowInsets().getSystemWindowInsetBottom()); }catch(Exception e){ return ShareUi.dp(this,16); } }

  private void go(){
    KeyguardManager km=getSystemService(KeyguardManager.class);
    if(km!=null&&km.isKeyguardLocked()){ toast("잠금을 먼저 풀어 주세요"); return; }
    if(spk!=null&&spk.isChecked()) CallService.speaker(true);
    if(!ShareShotBubble.canShow(this)){
      try{
        openOverlay=true;
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));
        toast("뉴니버스 전화를 켠 뒤 돌아와 주세요");
        return;
      }catch(Exception e){ openOverlay=false; }
    }
    startProjection();
  }

  @Override protected void onResume(){
    super.onResume();
    if(openOverlay){ openOverlay=false; startProjection(); }
  }

  private void startProjection(){
    MediaProjectionManager mpm=getSystemService(MediaProjectionManager.class);
    if(mpm==null){ toast("이 폰에서는 화면을 찍을 수 없어요"); return; }
    asked=true;
    try{
      Intent i;
      if(Build.VERSION.SDK_INT>=34) i=mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay());
      else i=mpm.createScreenCaptureIntent();
      startActivityForResult(i,RQ);
    }catch(Exception e){ toast("화면 찍기 창을 열지 못했어요"); }
  }

  @Override protected void onActivityResult(int rq,int rs,Intent d){
    super.onActivityResult(rq,rs,d);
    if(rq!=RQ) return;
    if(rs!=RESULT_OK||d==null){ toast("허용하지 않으면 화면을 찍을 수 없어요"); return; }
    try{
      Intent svc=new Intent(this,ShareCaptureService.class).setAction(ShareCaptureService.ACT_START);
      svc.putExtra("rc",rs); svc.putExtra("data",d);
      if(Build.VERSION.SDK_INT>=26) startForegroundService(svc); else startService(svc);
      leavingToService=true;
      finish();
    }catch(Exception e){ toast("화면 찍기를 시작하지 못했어요"); }
  }

  private void cancel(){ CallActivity.setShareBusy(false); finish(); }
  private void toast(String s){ Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }

  @Override public void onBackPressed(){ cancel(); }
  @Override protected void onDestroy(){
    if(!leavingToService && !isChangingConfigurations()) CallActivity.setShareBusy(false);
    super.onDestroy();
  }
}
