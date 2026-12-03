package kr.newniverse.gallery;

import android.app.Activity;
import android.view.WindowInsets;
import android.webkit.*;

/** 공용 도구: WebView 설정, 상태 표시줄·내비게이션 바 높이, 버전 줄 */
final class Nv {
  static final String VER="1-test";
  static final String PKG="kr.newniverse.gallery";

  /** 설정 화면 아래 줄: 설치된 패키지의 versionName·versionCode로 「버전 v14 (14)」. 런처는 · 기본판/추가판 */
  static String verLabel(String vn, long vc){
    String raw=vn==null?"":vn.trim();
    String name=raw.startsWith("0.")?raw.substring(2):raw;
    String ed=name.endsWith("-plus")?"추가판":name.endsWith("-basic")?"기본판":"";
    while(name.endsWith("-plus")||name.endsWith("-basic")||name.endsWith("-test")){
      int i=name.lastIndexOf('-'); if(i<=0) break; name=name.substring(0,i);
    }
    if(name.isEmpty()) return "버전 확인 안 됨";
    String s="버전 v"+name+(vc>0?" ("+vc+")":"");
    if(!ed.isEmpty()) s+=" · "+ed;
    return s;
  }
  static String pkgVerJson(android.content.Context c){
    org.json.JSONObject o=new org.json.JSONObject();
    String vn=""; long vc=0;
    try{
      android.content.pm.PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
      vn=pi.versionName==null?"":pi.versionName;
      vc=pi.getLongVersionCode();
    }catch(Exception e){}
    try{ o.put("vn",vn); o.put("vc",vc); o.put("label",verLabel(vn,vc)); }catch(Exception e){}
    return o.toString();
  }

  /** WebView 공통 설정. 서버 없이 화면은 assets, 사진은 MediaServer가 가짜 주소(https://nvmedia.invalid/…)로 내줘요. */
  static void setupWeb(Activity a,WebView w,Object bridge,MediaServer srv,String url){
    WebSettings s=w.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setTextZoom(100);
    s.setAllowFileAccess(false); s.setAllowContentAccess(false);
    s.setMediaPlaybackRequiresUserGesture(true);
    w.setBackgroundColor(0xFF05040F);
    w.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
    w.addJavascriptInterface(bridge,"NVGal");
    w.setWebChromeClient(new WebChromeClient());
    final int[] ins={0,0,0,0};
    w.setOnApplyWindowInsetsListener((v,wi)->{
      float d=v.getResources().getDisplayMetrics().density;
      android.graphics.Insets in=wi.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
      ins[0]=Math.round(in.top/d); ins[1]=Math.round(in.bottom/d); ins[2]=Math.round(in.left/d); ins[3]=Math.round(in.right/d);
      pushInsets((WebView)v,ins);
      return WindowInsets.CONSUMED;
    });
    w.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){ return !"file".equals(r.getUrl().getScheme()); }
      @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){ return srv.handle(r); }
      @Override public void onPageFinished(WebView v,String u){ pushInsets(v,ins); }
    });
    w.loadUrl(url);
  }
  static void pushInsets(WebView w,int[] ins){
    if(ins[0]<=0&&ins[1]<=0&&ins[2]<=0&&ins[3]<=0) return;
    int t=Math.min(Math.max(0,ins[0]),120), b=Math.min(Math.max(0,ins[1]),120), l=Math.min(Math.max(0,ins[2]),120), r=Math.min(Math.max(0,ins[3]),120);
    w.evaluateJavascript("(function(){var r=document.documentElement.style;r.setProperty('--sat','"+t+"px');r.setProperty('--sab','"+b+"px');r.setProperty('--sal','"+l+"px');r.setProperty('--sar','"+r+"px')})()",null);
  }
}
