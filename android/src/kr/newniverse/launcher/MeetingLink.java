package kr.newniverse.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import org.json.JSONObject;

/**
 * v56 회의 모드: 실제 동작(방해 금지·자동 답장 문자·요약)은 뉴니버스 전화의 상황 모드(ModeShortcutActivity)가 해요.
 * 이 클래스는 그 문을 부르는 인텐트를 만들고, 전화 앱이 켜져 있는 모드를 알려 주는 창구(ModeStateProvider)를 읽을 뿐이에요.
 * 전화 앱이 없거나 v11 보다 낮으면 「안내」만 하고 아무것도 켜지 않아요. (런처가 방해 금지·문자를 직접 다루지 않아요)
 */
final class MeetingLink {
  private MeetingLink(){}
  static final String PHONE="kr.newniverse.phone";
  static final String DOOR=PHONE+".ModeShortcutActivity";
  static final int NEED_VC=11;
  static final Uri STATE=Uri.parse("content://"+PHONE+".modestate/state");

  /** none(전화 앱 없음) / old(v11 보다 낮음) / ok */
  static String phoneStatus(Context c){
    try{
      PackageInfo pi=c.getPackageManager().getPackageInfo(PHONE,0);
      long vc=Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode;
      return vc>=NEED_VC?"ok":"old";
    }catch(Exception e){ return "none"; }
  }
  static long phoneVc(Context c){
    try{ PackageInfo pi=c.getPackageManager().getPackageInfo(PHONE,0); return Build.VERSION.SDK_INT>=28?pi.getLongVersionCode():pi.versionCode; }catch(Exception e){ return 0; }
  }

  /** act: on / off / extend. timer: 켤 때 분(0=직접 끌 때까지, 30·60·120), extend 는 늘릴 분 */
  static Intent intent(String act,int minutes){
    Intent i=new Intent("on".equals(act)?PHONE+".MODE_ON":"off".equals(act)?PHONE+".MODE_OFF":PHONE+".MODE_EXTEND");
    i.setClassName(PHONE,DOOR);
    if("on".equals(act)){ i.putExtra("mode","meeting"); i.putExtra("timer",minutes); i.putExtra("exclusive",true); i.putExtra("say","회의 중"); }
    else if("extend".equals(act)){ i.putExtra("minutes",minutes); }
    else i.putExtra("mode","meeting");
    return i;
  }

  /** 전화 앱이 알려 주는 지금 상태. {phone:ok|old|none, api:창구가 열렸나, id:켜진 모드(없으면 ""), start, end, now, dnd, sent, ver} */
  static String state(Context c){
    JSONObject o=new JSONObject();
    String ps=phoneStatus(c);
    try{
      o.put("phone",ps); o.put("api",false); o.put("id",""); o.put("start",0); o.put("end",0); o.put("now",System.currentTimeMillis()); o.put("dnd",false); o.put("sent",0); o.put("ver",phoneVc(c));
      if("ok".equals(ps)){
        Cursor q=null;
        try{
          q=c.getContentResolver().query(STATE,null,null,null,null);
          if(q!=null&&q.moveToFirst()){
            o.put("api",true);
            o.put("id",str(q,"id")); o.put("start",lng(q,"start")); o.put("end",lng(q,"end")); long n=lng(q,"now"); if(n>0) o.put("now",n);
            o.put("dnd",lng(q,"dnd")!=0); o.put("sent",lng(q,"sent")); o.put("ver",lng(q,"ver"));
          }
        }catch(Exception e){} finally{ try{ if(q!=null) q.close(); }catch(Exception e){} }
      }
    }catch(Exception e){}
    return o.toString();
  }
  private static String str(Cursor q,String n){ int i=q.getColumnIndex(n); return i<0||q.isNull(i)?"":q.getString(i); }
  private static long lng(Cursor q,String n){ int i=q.getColumnIndex(n); return i<0||q.isNull(i)?0:q.getLong(i); }

  /** 전화 앱 문이 돌려준 결과를 화면(JS)에 넘길 JSON. 번호·이름·문자 내용은 없음 */
  static String result(String act,int resultCode,Intent d){
    JSONObject o=new JSONObject();
    try{
      o.put("act",act==null?"":act);
      boolean got=resultCode==Activity.RESULT_OK&&d!=null&&d.hasExtra("ok");
      o.put("got",got);
      o.put("ok",got?d.getBooleanExtra("ok",false):resultCode==Activity.RESULT_OK);   // 옛 전화 앱(결과 없음)은 OK 만 믿음
      if(got){ o.put("mode",d.getStringExtra("mode")==null?"":d.getStringExtra("mode")); o.put("end",d.getLongExtra("end",0)); o.put("need",d.getStringExtra("need")==null?"":d.getStringExtra("need")); o.put("other",d.getStringExtra("other")==null?"":d.getStringExtra("other")); o.put("was",d.getBooleanExtra("was",false)); }
      else{ o.put("end",0); o.put("need",""); o.put("other",""); o.put("was",false); o.put("mode",""); }
    }catch(Exception e){}
    return o.toString();
  }
}
