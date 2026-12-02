package kr.newniverse.calendar;

import android.app.Activity;
import android.webkit.*;

/** 공용 도구: WebView 설정, 상태 표시줄·내비게이션 바 높이 */
final class Nv {
  static final String VER="2-test";
  static final String PKG="kr.newniverse.calendar";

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
  static String verLabel(android.content.Context c){
    try{
      android.content.pm.PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
      long vc=android.os.Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
      return verLabel(pi.versionName, vc);
    }catch(Exception e){ return "버전 확인 안 됨"; }
  }
  static String pkgVerJson(android.content.Context c){
    org.json.JSONObject o=new org.json.JSONObject();
    String vn=""; long vc=0;
    try{
      android.content.pm.PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
      vn=pi.versionName==null?"":pi.versionName;
      vc=android.os.Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
    }catch(Exception e){}
    try{ o.put("vn",vn); o.put("vc",vc); o.put("label",verLabel(vn,vc)); }catch(Exception e){}
    return o.toString();
  }
  static String pkgVersionName(android.content.Context c){
    try{
      String vn=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
      return vn==null?"":vn;
    }catch(Exception e){ return ""; }
  }

  static void setupWeb(Activity a,WebView w,Object bridge,String url){
    WebSettings s=w.getSettings();
    s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setTextZoom(100);
    s.setAllowFileAccess(false); s.setAllowContentAccess(false);
    w.setBackgroundColor(0xFF05040F);
    w.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
    w.addJavascriptInterface(bridge,"NVCal");
    w.setWebChromeClient(new WebChromeClient());
    final int[] ins={0,0};
    w.setOnApplyWindowInsetsListener((v,wi)->{ float d=v.getResources().getDisplayMetrics().density;
      ins[0]=Math.round(wi.getSystemWindowInsetTop()/d); ins[1]=Math.round(wi.getSystemWindowInsetBottom()/d); pushInsets((WebView)v,ins); return v.onApplyWindowInsets(wi); });
    w.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){ return !"file".equals(r.getUrl().getScheme()); }
      @Override public void onPageFinished(WebView v,String u){ pushInsets(v,ins); }
    });
    w.loadUrl(url);
  }
  static void pushInsets(WebView w,int[] ins){ if(ins[0]<=0&&ins[1]<=0) return; int t=Math.max(0,ins[0]), b=Math.max(0,ins[1]);
    t=Math.min(t,120); b=Math.min(b,120);
    w.evaluateJavascript("(function(){var r=document.documentElement.style;r.setProperty('--sat','max(env(safe-area-inset-top,0px), "+t+"px)');r.setProperty('--sab','max(env(safe-area-inset-bottom,0px), "+b+"px)')})()",null); }
}
