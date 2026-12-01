package kr.newniverse.launcher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import org.json.JSONObject;

/** 설정 화면 아래 줄: 설치된 패키지의 versionName·versionCode로 「버전 v53 (57) · 추가판」 */
final class Ver {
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
  static String verLabel(Context c){
    try{
      PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
      long vc=Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
      return verLabel(pi.versionName, vc);
    }catch(Exception e){ return "버전 확인 안 됨"; }
  }
  static String pkgVerJson(Context c){
    JSONObject o=new JSONObject();
    String vn=""; long vc=0;
    try{
      PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
      vn=pi.versionName==null?"":pi.versionName;
      vc=Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
    }catch(Exception e){}
    try{ o.put("vn",vn); o.put("vc",vc); o.put("label",verLabel(vn,vc)); }catch(Exception e){}
    return o.toString();
  }
}
