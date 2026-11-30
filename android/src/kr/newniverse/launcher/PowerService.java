package kr.newniverse.launcher;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * v44b 시험판: 안드로이드 전원 창만 띄운다 (GLOBAL_ACTION_POWER_DIALOG).
 * 끄거나 다시 시작하는 단추는 사용자가 직접 누르며, 이 서비스가 전원을 끄거나 다시 시작하지 않는다.
 * 화면 내용은 읽지 않음(canRetrieveWindowContent=false). 이벤트는 받아도 무시한다.
 *
 * v47c: 시스템가 붙이려면 서비스는 exported=true + BIND_ACCESSIBILITY_SERVICE 여야 한다.
 * performGlobalAction 은 반드시 메인 스레드에서 호출한다(웹뷰 브리지 스레드에서 부르면 false 가 나와
 * 「준비하는 중이에요」가 계속 뜰 수 있음).
 *
 * Play 스토어에 올리려면 이 서비스를 빼거나(./build.sh basic play 또는 ./build.sh plus play)
 * 접근성 선언서를 내야 한다. Flavor.POWER=false 인 판에는 이 클래스가 포함되지 않는다.
 */
public class PowerService extends AccessibilityService {
  static volatile PowerService inst;
  static volatile boolean pendDialog;
  final Handler ui=new Handler(Looper.getMainLooper());

  @Override protected void onServiceConnected(){
    inst=this;
    if(pendDialog){ pendDialog=false; ui.post(()->{ try{ performGlobalAction(GLOBAL_ACTION_POWER_DIALOG); }catch(Exception e){} }); }
  }
  @Override public boolean onUnbind(android.content.Intent i){ inst=null; return super.onUnbind(i); }
  @Override public void onDestroy(){ inst=null; super.onDestroy(); }
  @Override public void onAccessibilityEvent(AccessibilityEvent e){ /* 화면 내용은 읽지 않음. 이벤트는 무시. */ }
  @Override public void onInterrupt(){}

  /** 시험 전용: performGlobalAction 결과를 바꿔 볼 때만 씀(평소 null) */
  interface Act{ boolean run(AccessibilityService s,int action); }
  static volatile Act testAct;

  static boolean runAction(AccessibilityService s, int action){
    if(s==null) return false;
    if(testAct!=null) return testAct.run(s,action);
    if(Looper.myLooper()==Looper.getMainLooper()){
      try{ return s.performGlobalAction(action); }catch(Exception e){ return false; }
    }
    final boolean[] out={false};
    CountDownLatch latch=new CountDownLatch(1);
    new Handler(Looper.getMainLooper()).post(()->{
      try{ out[0]=s.performGlobalAction(action); }catch(Exception e){}
      latch.countDown();
    });
    try{ latch.await(1500, TimeUnit.MILLISECONDS); }catch(InterruptedException e){ Thread.currentThread().interrupt(); }
    return out[0];
  }

  /** 전원 창만 연다. 추가판에서 화면 끄기 서비스가 이미 켜져 있으면 그 서비스의 performGlobalAction만 빌린다(화면은 읽지 않음). */
  /** v49: 반드시 public — MainActivity가 반사(getMethod)로 부름. 패키지 전용이면 NoSuchMethodException으로 늘 실패(v44b~v48). */
  public static boolean dialog(){ return "ok".equals(open()); }

  /** ok=열림 · wait=서비스가 아직 안 붙음(붙으면 바로 염) · refused=붙었는데 안드로이드가 거절(performGlobalAction=false) */
  public static String open(){
    PowerService s=inst;
    if(s!=null){ pendDialog=false; return runAction(s, GLOBAL_ACTION_POWER_DIALOG)?"ok":"refused"; }
    try{
      Object o=Class.forName("kr.newniverse.launcher.LockService").getDeclaredField("inst").get(null);
      if(o instanceof AccessibilityService){ pendDialog=false; return runAction((AccessibilityService)o, GLOBAL_ACTION_POWER_DIALOG)?"ok":"refused"; }
    }catch(Throwable e){}
    pendDialog=true;
    return "wait";
  }
  public static boolean connected(){
    if(inst!=null) return true;
    try{ return Class.forName("kr.newniverse.launcher.LockService").getDeclaredField("inst").get(null)!=null; }catch(Throwable e){ return false; }
  }
}
