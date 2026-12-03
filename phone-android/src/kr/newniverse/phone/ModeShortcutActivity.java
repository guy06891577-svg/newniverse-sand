package kr.newniverse.phone;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;
import org.json.JSONObject;

/**
 * 화면 없이 모드를 켜고 끄는 문. 뉴니버스 런처의 「운전 중」 말 명령이나 바로가기가 부름.
 * 같은 뉴니버스 서명 앱(또는 이 앱 자신)이 부른 것만 따라요 — 다른 앱이 몰래 모드를 켤 수 없게.
 * 방해 금지 허용이 없으면 켜지 않고 모드 화면을 열어 허용을 안내해요.
 */
public class ModeShortcutActivity extends Activity {
  static final String ACTION_ON="kr.newniverse.phone.MODE_ON", ACTION_OFF="kr.newniverse.phone.MODE_OFF", ACTION_EXTEND="kr.newniverse.phone.MODE_EXTEND";

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    try{ handle(getIntent()); }catch(Exception e){}
    finish();
  }
  @Override protected void onNewIntent(Intent i){ super.onNewIntent(i); try{ handle(i); }catch(Exception e){} finish(); }

  /**
   * 부른 앱이 같은 서명인지. 부른 앱 이름은 startActivityForResult 로 불렀을 때만 시스템이 믿을 수 있게 알려 줘요
   * (인텐트에 적힌 「referrer」는 아무 앱이나 속일 수 있어서 쓰지 않아요).
   */
  boolean trusted(){
    try{
      String pkg=getCallingPackage();
      if(pkg==null) return false;
      if(pkg.equals(getPackageName())) return true;
      return getPackageManager().checkSignatures(pkg,getPackageName())==PackageManager.SIGNATURE_MATCH;
    }catch(Exception e){ return false; }
  }

  /**
   * v11: 부른 쪽(런처)이 결과를 알 수 있게 돌려줌 — ok(켜졌나/꺼졌나), mode, end(끝나는 시각 ms, 0이면 직접 끌 때까지),
   * need("dnd" = 방해 금지 허용이 필요해 안내 화면을 열었음), other(이미 켜진 다른 모드: 겹치지 않게 막았음), was(껐을 때 켜져 있었나)
   */
  void reply(boolean ok,String mode,long end,String need,String other,boolean was){
    Intent d=new Intent().putExtra("ok",ok).putExtra("mode",mode==null?"":mode).putExtra("end",end).putExtra("ver",Nv.VC);
    if(need!=null) d.putExtra("need",need);
    if(other!=null) d.putExtra("other",other);
    d.putExtra("was",was);
    setResult(RESULT_OK,d);
  }

  void handle(Intent i){
    if(i==null||!trusted()){ setResult(RESULT_CANCELED); return; }
    setResult(RESULT_OK);
    String act=i.getAction(); String mode=i.getStringExtra("mode");
    if(mode==null) mode=ModeDefs.fromSpeech(i.getStringExtra("say"));
    Context ctx=getApplicationContext();
    if(ACTION_OFF.equals(act)){
      JSONObject r=ModeManager.stop(ctx,"manual");
      Toast.makeText(this,r==null?"켜져 있는 모드가 없어요":"「"+ModeDefs.name(r.optString("id"))+"」을 껐어요",Toast.LENGTH_SHORT).show();
      reply(true,r==null?"":r.optString("id"),0,null,null,r!=null);
      if(r!=null) startActivity(new Intent(this,MainActivity.class).setAction(MainActivity.ACTION_MODES).putExtra("view","summary").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      return;
    }
    if(ACTION_EXTEND.equals(act)){   // v11: 회의 시간 늘리기 (런처의 「회의 중」 표시에서)
      int m=i.getIntExtra("minutes",30); if(m<5) m=5; if(m>240) m=240;
      JSONObject r=ModeManager.extend(ctx,m);
      JSONObject cur=ModeStore.active(ctx);
      reply(r.optBoolean("ok"),cur==null?"":cur.optString("id"),r.optLong("end"),null,null,cur!=null);
      Toast.makeText(this,r.optBoolean("ok")?"시간을 늘렸어요":"늘릴 수 있는 모드가 없어요",Toast.LENGTH_SHORT).show();
      return;
    }
    if(!ACTION_ON.equals(act)||!ModeDefs.valid(mode)) return;
    JSONObject cur=ModeStore.active(ctx);
    if(cur!=null&&!mode.equals(cur.optString("id"))&&i.getBooleanExtra("exclusive",false)){   // v11: 런처의 회의↔운전은 서로를 몰래 끄지 않고, 겹치면 막음
      reply(false,mode,0,null,cur.optString("id"),true);
      Toast.makeText(this,"「"+ModeDefs.name(cur.optString("id"))+"」이 켜져 있어요. 먼저 끄고 켜 주세요",Toast.LENGTH_SHORT).show();
      return;
    }
    if(!Dnd.granted(ctx)){   // 허용이 없으면 조용히 실패하지 않고 안내 화면으로
      reply(false,mode,0,"dnd",null,false);
      startActivity(new Intent(this,MainActivity.class).setAction(MainActivity.ACTION_MODES).putExtra("view","modes").putExtra("need","dnd").putExtra("mode",mode).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      return;
    }
    JSONObject r;
    if(i.hasExtra("timer")&&ModeDefs.timers(mode)){   // v11: 런처가 고른 시간(0=직접 끌 때까지). 전화 앱 설정의 기본 시간은 그대로 둠
      int tm=ModeDefs.timer(i.getIntExtra("timer",0));
      r=ModeManager.start(ctx,mode,0,tm>0?ModeManager.now()+tm*60000L:0,false);
    } else r=ModeManager.start(ctx,mode,ModeDefs.timers(mode)?ModeStore.cfg(ctx,mode).optInt("timer"):0);
    JSONObject now=ModeStore.active(ctx);
    reply(r.optBoolean("ok"),mode,now==null?0:now.optLong("end"),null,null,r.optBoolean("already"));
    Toast.makeText(this,r.optBoolean("ok")?"「"+ModeDefs.name(mode)+"」을 켰어요":"켜지 못했어요",Toast.LENGTH_SHORT).show();
  }
}
