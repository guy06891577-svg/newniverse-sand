package kr.newniverse.phone;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import org.json.JSONObject;

/**
 * v11: 지금 켜진 상황 모드를 같은 뉴니버스 서명 앱(런처)에게만 알려 주는 읽기 전용 창구.
 * 런처가 위쪽 「회의 중 · 남은 시간」 표시를 그리고, 회의와 운전이 겹치지 않게 확인하는 데만 써요.
 * 내용: 어떤 모드인지 · 시작/끝 시각 · 방해 금지 여부 · 자동 답장 보낸 수. 전화번호·이름·문자 내용은 담지 않아요.
 * 서명이 다른 앱이 부르면 빈 결과를 줘요.
 */
public class ModeStateProvider extends ContentProvider {
  static final String AUTH="kr.newniverse.phone.modestate";
  static final Uri URI=Uri.parse("content://"+AUTH+"/state");
  static final String[] COLS={"id","start","end","now","dnd","sent","ver"};
  /** 시험에서 부른 앱 이름을 바꿔 끼우려고 (null이면 시스템이 알려 주는 값) */
  static volatile String callerOverride=null;

  @Override public boolean onCreate(){ return true; }

  boolean trusted(String pkg){
    try{
      Context c=getContext(); if(c==null||pkg==null) return false;
      if(pkg.equals(c.getPackageName())) return true;
      return c.getPackageManager().checkSignatures(pkg,c.getPackageName())==PackageManager.SIGNATURE_MATCH;
    }catch(Exception e){ return false; }
  }

  /** 안 켜져 있으면 id 가 빈 한 줄. 부른 쪽이 믿을 수 없으면 줄 없음 */
  static MatrixCursor build(Context c,boolean trusted){
    MatrixCursor m=new MatrixCursor(COLS);
    if(!trusted) return m;
    ModeManager.tick(c);
    JSONObject a=ModeStore.active(c);
    if(a==null) m.addRow(new Object[]{"",0L,0L,ModeManager.now(),0,0,Nv.VC});
    else m.addRow(new Object[]{a.optString("id"),a.optLong("start"),a.optLong("end"),ModeManager.now(),a.optBoolean("dnd")?1:0,a.optInt("sent"),Nv.VC});
    return m;
  }

  @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){
    String who=callerOverride!=null?callerOverride:getCallingPackage();
    return build(getContext(),trusted(who));
  }
  @Override public String getType(Uri u){ return "vnd.android.cursor.item/vnd.kr.newniverse.modestate"; }
  @Override public Uri insert(Uri u,ContentValues v){ return null; }
  @Override public int delete(Uri u,String s,String[] a){ return 0; }
  @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
}
