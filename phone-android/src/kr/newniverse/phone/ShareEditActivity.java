package kr.newniverse.phone;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.InputStream;

/** 찍은(또는 받은) 사진에 그리기·화살표·동그라미·가리기를 그린 뒤, 확인을 거쳐 공유 시트로 보냄 */
public class ShareEditActivity extends Activity {
  ShareDrawView draw;
  LinearLayout confirm;
  TextView hint, undoLab;
  int tool=ShareDrawView.PEN;
  View btnPen, btnArrow, btnCircle, btnBlur, btnUndo;
  boolean loaded;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    if(getIntent()!=null && getIntent().getBooleanExtra("secure",false)){ showSecure(); return; }
    setContentView(build());
    load(getIntent());
  }
  @Override protected void onNewIntent(Intent i){ super.onNewIntent(i); setIntent(i); if(i!=null&&i.getBooleanExtra("secure",false)){ showSecure(); return; } load(i); }

  private void showSecure(){
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(ShareUi.BG);
    int p=ShareUi.dp(this,24);
    root.setPadding(p,p+ShareUi.dp(this,24),p,p+ShareUi.dp(this,16));
    root.setGravity(Gravity.CENTER_HORIZONTAL);
    TextView t=ShareUi.text(this,"은행 같은 보안 화면은 찍을 수 없어요",22,ShareUi.FG,true);
    t.setGravity(Gravity.CENTER); t.setPadding(0,ShareUi.dp(this,40),0,ShareUi.dp(this,12));
    TextView s=ShareUi.text(this,"비밀번호·인증번호·은행 앱처럼 보안이 걸린 화면은 사진이 검게만 나와요. 다른 화면을 열고 다시 찍어 주세요.",16,ShareUi.SUB,false);
    s.setGravity(Gravity.CENTER); s.setLineSpacing(ShareUi.dp(this,4),1f);
    Button again=ShareUi.pill(this,"다시 찍기",true);
    again.setOnClickListener(v->{ startActivity(new Intent(this,ShareConsentActivity.class)); finish(); });
    Button close=ShareUi.pill(this,"닫기",false);
    close.setOnClickListener(v->done());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.topMargin=ShareUi.dp(this,16);
    root.addView(t); root.addView(s); root.addView(again,lp); root.addView(close,lp);
    setContentView(root);
  }

  private View build(){
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(ShareUi.BG);
    int side=ShareUi.dp(this,14);

    LinearLayout top=new LinearLayout(this);
    top.setOrientation(LinearLayout.VERTICAL);
    top.setPadding(side,ShareUi.dp(this,18)+ShareUi.dp(this,10),side,ShareUi.dp(this,8));
    TextView title=ShareUi.text(this,"화면에 그리기",20,ShareUi.FG,true);
    hint=ShareUi.text(this,"손가락으로 자유롭게 그리거나, 화살표·동그라미·가리기를 쓸 수 있어요",14,ShareUi.SUB,false);
    hint.setPadding(0,ShareUi.dp(this,6),0,0);
    hint.setLineSpacing(ShareUi.dp(this,3),1f);
    top.addView(title); top.addView(hint);
    root.addView(top,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));

    FrameLayout stage=new FrameLayout(this);
    draw=new ShareDrawView(this);
    draw.setTool(tool);
    draw.listener=()->refreshUndo();
    stage.addView(draw,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
    confirm=confirmLayer();
    confirm.setVisibility(View.GONE);
    stage.addView(confirm,new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
    root.addView(stage,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));

    LinearLayout tools=new LinearLayout(this);
    tools.setOrientation(LinearLayout.HORIZONTAL);
    tools.setPadding(side,ShareUi.dp(this,8),side,ShareUi.dp(this,6));
    tools.setGravity(Gravity.CENTER);
    btnPen=toolBtn("그리기",ShareDrawView.PEN);
    btnArrow=toolBtn("화살표",ShareDrawView.ARROW);
    btnCircle=toolBtn("동그라미",ShareDrawView.CIRCLE);
    btnBlur=toolBtn("가리기",ShareDrawView.BLUR);
    btnUndo=undoBtn();
    LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    tp.rightMargin=ShareUi.dp(this,4);
    tools.addView(btnPen,tp);
    tools.addView(btnArrow,new LinearLayout.LayoutParams(tp));
    tools.addView(btnCircle,new LinearLayout.LayoutParams(tp));
    tools.addView(btnBlur,new LinearLayout.LayoutParams(tp));
    LinearLayout.LayoutParams up=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    tools.addView(btnUndo,up);
    root.addView(tools);
    paintTools();

    LinearLayout row=new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setPadding(side,ShareUi.dp(this,4),side,ShareUi.dp(this,14)+ShareUi.dp(this,8));
    Button cancel=ShareUi.pill(this,"닫기",false); cancel.setOnClickListener(v->done());
    Button send=ShareUi.pill(this,"보내기",true); send.setOnClickListener(v->askConfirm());
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1);
    LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1); rp.leftMargin=ShareUi.dp(this,10);
    row.addView(cancel,lp); row.addView(send,rp);
    root.addView(row);
    return root;
  }

  private LinearLayout confirmLayer(){
    LinearLayout box=new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setGravity(Gravity.CENTER);
    box.setBackgroundColor(0xE605040F);
    box.setPadding(ShareUi.dp(this,22),ShareUi.dp(this,22),ShareUi.dp(this,22),ShareUi.dp(this,22));
    box.setClickable(true);
    TextView q=ShareUi.text(this,"이 사진을 보낼까요?",22,ShareUi.FG,true);
    q.setGravity(Gravity.CENTER);
    TextView s=ShareUi.text(this,"카카오톡이나 문자를 고를 수 있어요. 고르기 전에는 어디에도 보내지 않아요.",15,ShareUi.SUB,false);
    s.setGravity(Gravity.CENTER); s.setPadding(0,ShareUi.dp(this,10),0,ShareUi.dp(this,22));
    s.setLineSpacing(ShareUi.dp(this,3),1f);
    Button go=ShareUi.pill(this,"보내기",true); go.setOnClickListener(v->doShare());
    Button back=ShareUi.pill(this,"다시 그리기",false); back.setOnClickListener(v->confirm.setVisibility(View.GONE));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    lp.topMargin=ShareUi.dp(this,10);
    box.addView(q); box.addView(s); box.addView(go,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT)); box.addView(back,lp);
    return box;
  }

  private View toolBtn(String label,int t){
    LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
    col.setPadding(0,ShareUi.dp(this,6),0,ShareUi.dp(this,6));
    TextView tv=ShareUi.text(this,label,12,ShareUi.FG,true); tv.setGravity(Gravity.CENTER);
    col.addView(tv);
    col.setOnClickListener(v->{ tool=t; if(draw!=null) draw.setTool(t); paintTools(); hintFor(t); });
    col.setTag(t);
    return col;
  }
  private View undoBtn(){
    LinearLayout col=new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL); col.setGravity(Gravity.CENTER_HORIZONTAL);
    col.setPadding(0,ShareUi.dp(this,6),0,ShareUi.dp(this,6));
    undoLab=ShareUi.text(this,"되돌리기",12,ShareUi.DIM,true); undoLab.setGravity(Gravity.CENTER);
    col.addView(undoLab);
    col.setOnClickListener(v->{ if(draw!=null) draw.undo(); refreshUndo(); });
    return col;
  }
  private void paintTools(){
    for(View v:new View[]{btnPen,btnArrow,btnCircle,btnBlur}){
      if(v==null) continue;
      boolean on=v.getTag()!=null && ((Integer)v.getTag())==tool;
      float r=ShareUi.dp(this,16);
      v.setBackground(on?ShareUi.accBg(r):ShareUi.glassBg(r));
      if(v instanceof ViewGroup){ View ch=((ViewGroup)v).getChildAt(0); if(ch instanceof TextView) ((TextView)ch).setTextColor(on?ShareUi.ON_ACC:ShareUi.FG); }
    }
  }
  private void hintFor(int t){
    if(hint==null) return;
    if(t==ShareDrawView.BLUR) hint.setText("가리고 싶은 부분을 손가락으로 네모나게 문질러 주세요");
    else if(t==ShareDrawView.CIRCLE) hint.setText("동그라미를 그릴 자리를 손가락으로 밀어 주세요");
    else if(t==ShareDrawView.PEN) hint.setText("손가락으로 자유롭게 그려 주세요");
    else hint.setText("화살표를 그릴 시작점에서 끝점까지 밀어 주세요");
  }
  private void refreshUndo(){ if(undoLab!=null) undoLab.setTextColor(draw!=null&&draw.canUndo()?ShareUi.FG:ShareUi.DIM); }

  private void load(Intent i){
    if(i==null) return;
    Bitmap bmp=null;
    if(i.getBooleanExtra("fromCapture",false)){
      java.io.File f=SharePhotoProvider.file(this);
      if(f.exists()) bmp=BitmapFactory.decodeFile(f.getAbsolutePath());
    }
    if(bmp==null){
      Uri u=streamUri(i);
      if(u!=null) bmp=decode(u);
    }
    if(bmp==null){ Toast.makeText(this,"사진을 열지 못했어요",Toast.LENGTH_LONG).show(); done(); return; }
    bmp=ShareLogic.downscale(ShareLogic.mutableCopy(bmp),1080);
    loaded=true;
    if(draw!=null) draw.setBitmap(bmp);
    refreshUndo();
  }

  private Uri streamUri(Intent i){
    Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);
    if(u==null) u=i.getData();
    return u;
  }
  private Bitmap decode(Uri u){
    try(InputStream in=getContentResolver().openInputStream(u)){
      if(in==null) return null;
      return BitmapFactory.decodeStream(in);
    }catch(Exception e){ return null; }
  }

  private void askConfirm(){
    if(draw==null||draw.result()==null){ Toast.makeText(this,"보낼 사진이 없어요",Toast.LENGTH_LONG).show(); return; }
    confirm.setVisibility(View.VISIBLE);
  }
  private void doShare(){
    Bitmap b=draw==null?null:draw.result();
    if(b==null){ Toast.makeText(this,"보낼 사진이 없어요",Toast.LENGTH_LONG).show(); return; }
    SharePhotoProvider.wipeOld(this);
    if(!ShareLogic.savePng(b,SharePhotoProvider.file(this))){ Toast.makeText(this,"사진을 저장하지 못했어요",Toast.LENGTH_LONG).show(); return; }
    try{
      startActivity(ShareLogic.chooser(this,SharePhotoProvider.URI));
      confirm.setVisibility(View.GONE);
    }catch(Exception e){ Toast.makeText(this,"보내기 창을 열지 못했어요",Toast.LENGTH_LONG).show(); }
  }

  private void done(){ CallActivity.setShareBusy(false); finish(); }
  @Override public void onBackPressed(){
    if(confirm!=null&&confirm.getVisibility()==View.VISIBLE){ confirm.setVisibility(View.GONE); return; }
    done();
  }
  @Override protected void onDestroy(){
    if(!isChangingConfigurations()) CallActivity.setShareBusy(false);
    super.onDestroy();
  }
}
