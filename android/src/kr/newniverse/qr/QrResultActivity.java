package kr.newniverse.qr;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;

/**
 * QR 결과 화면 (런처·갤러리 공용). 읽은 내용을 먼저 보여 주기만 하고, 아무것도 저절로 열지 않아요.
 * v61/갤러리 v4: 「열기」(주소)와 「앱으로 열기」(앱 전용 연결)는 결과 바로 아래 맨 위에 크게, 주의 문구는 그 아래. 주소 글자를 눌러도 「열기」와 같음.
 * 주소: 전체 주소 + 「열기」「복사」「공유」 · 앱 연결: 「앱으로 열기」「복사」「공유」 · 와이파이: 이름·비밀번호 + 「연결하기」「비밀번호 복사」 · 전화·문자·메일·위치·연락처·글자: 알맞은 단추.
 * extra "raws": 읽은 내용 JSON 배열, "again": 1이면 「다시 읽기」 단추(카메라), "src": 안내 문구용(camera/photo)
 */
public class QrResultActivity extends Activity {
  public static final String EXTRA_RAWS="raws", EXTRA_AGAIN="again", EXTRA_SRC="src";
  public static final int RESULT_AGAIN=RESULT_FIRST_USER+7;
  final ArrayList<String> raws=new ArrayList<>();
  int sel=0; boolean showPw=false;
  LinearLayout root;
  float d;

  int dp(float v){ return Math.round(v*d); }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    d=getResources().getDisplayMetrics().density;
    try{ JSONArray a=new JSONArray(getIntent().getStringExtra(EXTRA_RAWS)); for(int i=0;i<a.length();i++){ String s=a.optString(i,null); if(s!=null&&!s.isEmpty()) raws.add(s); } }catch(Exception e){}
    Window w=getWindow();
    w.setStatusBarColor(0xFF07061A); w.setNavigationBarColor(0xFF07061A);
    ScrollView sv=new ScrollView(this);
    sv.setBackground(bg());
    root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
    root.setPadding(dp(18),dp(14),dp(18),dp(24));
    sv.addView(root,new ScrollView.LayoutParams(-1,-2));
    sv.setOnApplyWindowInsetsListener((v,ins)->{
      int t,bt;
      if(Build.VERSION.SDK_INT>=30){ android.graphics.Insets i=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()); t=i.top; bt=i.bottom; }
      else { t=ins.getSystemWindowInsetTop(); bt=ins.getSystemWindowInsetBottom(); }
      root.setPadding(dp(18),t+dp(10),dp(18),bt+dp(24)); return ins; });
    setContentView(sv);
    paint();
  }

  GradientDrawable bg(){ return new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF0B0A24,0xFF07061A,0xFF0D0922}); }
  GradientDrawable glass(int radius){ GradientDrawable g=new GradientDrawable(); g.setColor(0x14FFFFFF); g.setCornerRadius(dp(radius)); g.setStroke(dp(1),0x2EFFFFFF); return g; }
  GradientDrawable accent(int radius){ GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF6FD3FF,0xFF8F6BFF}); g.setCornerRadius(dp(radius)); return g; }

  TextView tv(String s,float sp,int color,boolean bold){
    TextView t=new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color); if(bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setLineSpacing(0,1.15f); return t;
  }

  interface Tap { void go(); }
  TextView btn(String label,boolean primary,Tap tap){
    TextView t=tv(label,17,primary?0xFF0A0820:0xFFF5F3FF,true); t.setGravity(Gravity.CENTER);
    t.setBackground(primary?accent(18):glass(18)); t.setMinHeight(dp(52)); t.setPadding(dp(10),dp(8),dp(10),dp(8));
    t.setClickable(true); t.setFocusable(true);
    t.setOnClickListener(v->tap.go());
    return t;
  }
  LinearLayout row(View... vs){
    LinearLayout r=new LinearLayout(this); r.setOrientation(LinearLayout.HORIZONTAL);
    for(int i=0;i<vs.length;i++){ LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1); if(i>0) lp.leftMargin=dp(10); r.addView(vs[i],lp); }
    LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2); rp.topMargin=dp(10); r.setLayoutParams(rp);
    return r;
  }
  void add(View v,int top){ LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(top); root.addView(v,lp); }

  void paint(){
    root.removeAllViews();
    LinearLayout head=new LinearLayout(this); head.setOrientation(LinearLayout.HORIZONTAL); head.setGravity(Gravity.CENTER_VERTICAL);
    TextView back=tv("‹",30,0xFFF5F3FF,false); back.setGravity(Gravity.CENTER); back.setContentDescription("뒤로");
    back.setOnClickListener(v->finish()); head.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));
    TextView h=tv("QR 읽기 결과",21,0xFFF5F3FF,true); h.setPadding(dp(6),0,0,0); head.addView(h);
    root.addView(head);

    if(raws.isEmpty()){
      LinearLayout c=card(); c.addView(tv("QR 코드를 찾지 못했어요",19,0xFFF5F3FF,true));
      boolean photo="photo".equals(getIntent().getStringExtra(EXTRA_SRC));
      TextView m=tv(photo?"이 사진에서는 QR 코드가 보이지 않아요. QR이 작게 나왔거나 흐리면 잘 안 읽힐 수 있어요.":"QR 코드를 읽지 못했어요. 다시 한번 비춰 주세요.",15.5f,0xFFD4D0F0,false);
      c.addView(m,mlp(8)); add(c,14);
      if(getIntent().getIntExtra(EXTRA_AGAIN,0)==1) add(row(btn("다시 읽기",true,this::again)),14);
      add(row(btn("닫기",getIntent().getIntExtra(EXTRA_AGAIN,0)!=1,this::finish)),0);
      return;
    }

    if(raws.size()>1){
      add(tv("QR 코드 "+raws.size()+"개를 찾았어요. 눌러서 골라 보세요.",15,0xFFD4D0F0,false),10);
      LinearLayout chips=new LinearLayout(this); chips.setOrientation(LinearLayout.HORIZONTAL);
      for(int i=0;i<raws.size();i++){ final int k=i; TextView c=btn((i+1)+"번",i==sel,()->{ sel=k; showPw=false; paint(); });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1); if(i>0) lp.leftMargin=dp(8); chips.addView(c,lp); }
      add(chips,8);
    }

    QrParse.Result r=QrParse.parse(raws.get(Math.min(sel,raws.size()-1)));
    LinearLayout c=card();
    c.addView(tv(r.title,14,0xFF9FD8FF,true));
    String main=r.kind.equals("url")?r.main:(r.main.isEmpty()?r.raw:r.main);
    TextView mv=tv(main,r.kind.equals("url")?19:20,0xFFF5F3FF,true);
    boolean urlTap=r.kind.equals("url")&&!r.url.isEmpty();
    if(urlTap){
      // 주소 글자를 눌러도 「열기」와 똑같이 (누를 때만 열림). 글자 고르기는 끄고 누를 수 있게.
      final String openUrl=r.url;
      mv.setTextColor(0xFF9FD8FF); mv.setPaintFlags(mv.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
      mv.setClickable(true); mv.setFocusable(true); mv.setContentDescription("주소 "+openUrl+". 누르면 열어요");
      mv.setPadding(0,dp(4),0,dp(4));
      mv.setOnClickListener(v->open(new Intent(Intent.ACTION_VIEW,Uri.parse(openUrl)),"열 수 있는 앱이 없어요"));
      c.addView(mv,mlp(6));
      c.addView(tv("주소 글자를 눌러도 열려요",13,0xFFC4C0E0,false),mlp(2));
    } else {
      mv.setTextIsSelectable(true);
      c.addView(mv,mlp(6));
    }
    for(QrParse.Field f:r.fields){
      if(r.kind.equals("wifi")&&f.label.equals("와이파이 이름")) continue;
      LinearLayout fr=new LinearLayout(this); fr.setOrientation(LinearLayout.HORIZONTAL); fr.setGravity(Gravity.CENTER_VERTICAL);
      TextView l=tv(f.label,14.5f,0xFFC4C0E0,true); fr.addView(l,new LinearLayout.LayoutParams(dp(104),-2));
      String val=f.value; if(f.secret&&!showPw) val=mask(val);
      TextView v=tv(val,16,0xFFF5F3FF,false); v.setTextIsSelectable(true); fr.addView(v,new LinearLayout.LayoutParams(0,-2,1));
      if(f.secret){ TextView s=tv(showPw?"숨기기":"보기",14,0xFF9FD8FF,true); s.setPadding(dp(10),dp(6),dp(4),dp(6)); s.setOnClickListener(x->{ showPw=!showPw; paint(); }); fr.addView(s); }
      c.addView(fr,mlp(10));
    }
    add(c,14);

    // 맨 위 큰 단추: 결과 바로 아래
    if(r.kind.equals("url")&&!r.url.isEmpty()){
      TextView ob=btn("열기",true,()->open(new Intent(Intent.ACTION_VIEW,Uri.parse(r.url)),"열 수 있는 앱이 없어요"));
      ob.setMinHeight(dp(60)); ob.setTextSize(19);
      add(row(ob),12);
    } else if(r.kind.equals("app")&&!r.appUri.isEmpty()){
      final String appUri=r.appUri;
      TextView ob=btn("앱으로 열기",true,()->openApp(appUri));
      ob.setMinHeight(dp(60)); ob.setTextSize(19);
      add(row(ob),12);
      TextView who=tv(appLine(appUri),14.5f,0xFFD4D0F0,false); who.setGravity(Gravity.CENTER);
      add(who,8);
    }

    for(String wn:r.warnings){
      LinearLayout wc=new LinearLayout(this); wc.setOrientation(LinearLayout.HORIZONTAL);
      GradientDrawable g=new GradientDrawable(); g.setColor(0x1F8F6BFF); g.setCornerRadius(dp(16)); g.setStroke(dp(1),0x558F6BFF); wc.setBackground(g);
      wc.setPadding(dp(14),dp(11),dp(14),dp(11));
      wc.addView(tv(wn,14.5f,0xFFE3DCFF,false));
      add(wc,10);
    }

    boolean topBtn=(r.kind.equals("url")&&!r.url.isEmpty())||(r.kind.equals("app")&&!r.appUri.isEmpty());
    add(tv(topBtn?"내용을 확인한 뒤 단추를 눌러 주세요. 저절로 열리지는 않아요.":"내용을 확인한 뒤 아래 단추를 눌러 주세요. 저절로 열리지는 않아요.",13.5f,0xFFC4C0E0,false),14);

    switch(r.kind){
      case "url": {
        // 「열기」는 위에서 결과 바로 아래에 크게 둠
        add(row(btn("복사",false,()->copy(r.url.isEmpty()?r.main:r.url,false)),btn("공유",false,()->share(r.url.isEmpty()?r.main:r.url))),0);
        break; }
      case "app": {
        add(row(btn("복사",false,()->copy(r.main,false)),btn("공유",false,()->share(r.main))),0);
        break; }
      case "wifi": {
        boolean canConnect=!r.ssid.isEmpty()&&Build.VERSION.SDK_INT>=30;
        if(canConnect) add(row(btn("연결하기",true,()->wifiConnect(r))),4);
        else if(!r.ssid.isEmpty()) add(row(btn("와이파이 설정 열기",true,()->open(new Intent(Settings.ACTION_WIFI_SETTINGS),"와이파이 설정을 열 수 없어요"))),4);
        if(!r.password.isEmpty()) add(row(btn("비밀번호 복사",false,()->copy(r.password,true)),btn("이름 복사",false,()->copy(r.ssid,false))),0);
        else if(!r.ssid.isEmpty()) add(row(btn("이름 복사",false,()->copy(r.ssid,false))),0);
        break; }
      case "tel": {
        add(row(btn("전화 걸기",true,()->open(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",r.phone,null)),"전화 앱을 열 수 없어요")),
                btn("문자 보내기",false,()->open(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",r.phone,null)),"문자 앱을 열 수 없어요"))),4);
        add(row(btn("복사",false,()->copy(r.phone,false)),btn("공유",false,()->share(r.phone))),0);
        break; }
      case "sms": {
        Intent i=new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",r.phone,null)); if(!r.body.isEmpty()) i.putExtra("sms_body",r.body);
        add(row(btn("문자 쓰기",true,()->open(i,"문자 앱을 열 수 없어요")),btn("복사",false,()->copy(r.raw,false))),4);
        add(row(btn("공유",false,()->share(r.raw))),0);
        break; }
      case "email": {
        Intent i=new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+Uri.encode(r.email)));
        if(!r.subject.isEmpty()) i.putExtra(Intent.EXTRA_SUBJECT,r.subject);
        if(!r.body.isEmpty()) i.putExtra(Intent.EXTRA_TEXT,r.body);
        add(row(btn("메일 쓰기",true,()->open(i,"메일 앱을 열 수 없어요")),btn("복사",false,()->copy(r.email,false))),4);
        add(row(btn("공유",false,()->share(r.raw))),0);
        break; }
      case "geo": {
        add(row(btn("지도에서 보기",true,()->open(new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+r.lat+","+r.lng+"?q="+r.lat+","+r.lng)),"지도 앱을 열 수 없어요")),
                btn("복사",false,()->copy(r.lat+", "+r.lng,false))),4);
        add(row(btn("공유",false,()->share(r.main))),0);
        break; }
      case "contact": {
        if(!r.phone.isEmpty()) add(row(btn("전화 걸기",true,()->open(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",r.phone,null)),"전화 앱을 열 수 없어요")),
                btn("문자 보내기",false,()->open(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",r.phone,null)),"문자 앱을 열 수 없어요"))),4);
        else if(!r.email.isEmpty()) add(row(btn("메일 쓰기",true,()->open(new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+Uri.encode(r.email))),"메일 앱을 열 수 없어요"))),4);
        add(row(btn("복사",false,()->copy(r.raw,false)),btn("공유",false,()->share(r.raw))),0);
        break; }
      default: {
        add(row(btn("복사",true,()->copy(r.main.isEmpty()?r.raw:r.main,false)),btn("공유",false,()->share(r.main.isEmpty()?r.raw:r.main))),4);
      }
    }
    if(getIntent().getIntExtra(EXTRA_AGAIN,0)==1) add(row(btn("다시 읽기",false,this::again)),0);
    add(row(btn("닫기",false,this::finish)),0);
  }

  void again(){ setResult(RESULT_AGAIN); finish(); }

  LinearLayout card(){ LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setBackground(glass(22)); c.setPadding(dp(18),dp(16),dp(18),dp(16)); return c; }
  LinearLayout.LayoutParams mlp(int top){ LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(top); return lp; }
  static String mask(String s){ StringBuilder b=new StringBuilder(); for(int i=0;i<s.length();i++) b.append('●'); return b.toString(); }

  /** 앱 전용 연결 열기: 「앱으로 열기」를 눌렀을 때만. ACTION_VIEW 로만 열고, Intent 글자(intent:)는 쓰지 않아요. */
  void openApp(String uri){
    QrParse.Result chk=QrParse.parse(uri);
    if(!chk.kind.equals("app")||chk.appUri.isEmpty()){ Toast.makeText(this,"열 수 있는 연결이 아니에요",Toast.LENGTH_SHORT).show(); return; }
    try{
      Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(chk.appUri));
      startActivity(i);
    }catch(android.content.ActivityNotFoundException e){
      Toast.makeText(this,"열 수 있는 앱이 없어요",Toast.LENGTH_LONG).show();
    }catch(Exception e){
      Toast.makeText(this,"이 연결은 열 수 없어요",Toast.LENGTH_LONG).show();
    }
  }

  /** 어느 앱이 열리는지 한 줄. 안드로이드 11+ 에서는 다른 앱이 보이지 않을 수 있어, 모르면 조심 문구로 대신해요. */
  String appLine(String uri){
    final String unknown="다른 앱이 열려요. 아는 QR일 때만 눌러 주세요";
    try{
      android.content.pm.PackageManager pm=getPackageManager();
      Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(uri));
      java.util.List<android.content.pm.ResolveInfo> l=pm.queryIntentActivities(i,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
      java.util.LinkedHashSet<String> names=new java.util.LinkedHashSet<>();
      if(l!=null) for(android.content.pm.ResolveInfo ri:l){
        if(ri.activityInfo==null||!ri.activityInfo.exported) continue;
        String pk=ri.activityInfo.packageName;
        if(pk==null||pk.equals("android")||pk.equals(getPackageName())) continue;
        CharSequence lb=ri.loadLabel(pm);
        if(lb!=null&&lb.toString().trim().length()>0) names.add(lb.toString().trim());
      }
      if(names.size()==1) return names.iterator().next()+" 앱이 열려요";
      if(names.size()>1) return "열 수 있는 앱이 여러 개예요. 아는 QR일 때만 눌러 주세요";
    }catch(Exception e){}
    return unknown;
  }

  void open(Intent i,String fail){
    try{ startActivity(i); }catch(Exception e){ Toast.makeText(this,fail,Toast.LENGTH_SHORT).show(); }
  }
  void copy(String s,boolean secret){
    try{
      ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      ClipData cd=ClipData.newPlainText("뉴니버스 QR",s==null?"":s);
      if(secret&&Build.VERSION.SDK_INT>=33){ android.os.PersistableBundle pb=new android.os.PersistableBundle(); pb.putBoolean("android.content.extra.IS_SENSITIVE",true); cd.getDescription().setExtras(pb); }
      cm.setPrimaryClip(cd);
      if(Build.VERSION.SDK_INT<33) Toast.makeText(this,secret?"비밀번호를 복사했어요":"복사했어요",Toast.LENGTH_SHORT).show();
    }catch(Exception e){ Toast.makeText(this,"복사하지 못했어요",Toast.LENGTH_SHORT).show(); }
  }
  void share(String s){
    try{ Intent i=new Intent(Intent.ACTION_SEND); i.setType("text/plain"); i.putExtra(Intent.EXTRA_TEXT,s==null?"":s); startActivity(Intent.createChooser(i,"공유")); }
    catch(Exception e){ Toast.makeText(this,"공유할 수 없어요",Toast.LENGTH_SHORT).show(); }
  }

  /** 와이파이 연결: 안드로이드 11+ 의 「네트워크 추가」 확인 창을 띄워요(사용자가 저장을 눌러야 연결). 비밀번호는 그 창에만 넘겨요. */
  void wifiConnect(QrParse.Result r){
    if(Build.VERSION.SDK_INT<30){ open(new Intent(Settings.ACTION_WIFI_SETTINGS),"와이파이 설정을 열 수 없어요"); return; }
    try{
      WifiNetworkSuggestion.Builder b=new WifiNetworkSuggestion.Builder().setSsid(r.ssid);
      String a=r.authLabel;
      if(!r.password.isEmpty()){
        if("WPA3".equals(a)) b.setWpa3Passphrase(r.password);
        else if(!"WEP".equals(a)) b.setWpa2Passphrase(r.password);
      }
      if(r.hidden) b.setIsHiddenSsid(true);
      ArrayList<WifiNetworkSuggestion> list=new ArrayList<>(); list.add(b.build());
      Intent i=new Intent(Settings.ACTION_WIFI_ADD_NETWORKS);
      i.putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST,list);
      startActivityForResult(i,91);
    }catch(Exception e){
      if(!r.password.isEmpty()) copy(r.password,true);
      Toast.makeText(this,"연결 창을 열 수 없어 비밀번호를 복사했어요. 와이파이 설정에서 붙여 넣어 주세요",Toast.LENGTH_LONG).show();
      open(new Intent(Settings.ACTION_WIFI_SETTINGS),"와이파이 설정을 열 수 없어요");
    }
  }
  @Override protected void onActivityResult(int req,int res,Intent data){
    super.onActivityResult(req,res,data);
    if(req==91&&res==RESULT_OK) Toast.makeText(this,"와이파이 저장을 마쳤어요",Toast.LENGTH_SHORT).show();
  }
}
