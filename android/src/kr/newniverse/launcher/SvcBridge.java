package kr.newniverse.launcher;

/**
 * v49: 접근성 서비스(PowerService·LockService) 부르기.
 * Play판·기본판에서는 클래스가 빠지므로 직접 참조하지 않고 반사로 부른다.
 * getMethod는 public 메서드만 찾는다 — 서비스 쪽 메서드가 public static 이어야 한다(v48까지 이 때문에 늘 실패).
 */
final class SvcBridge {
  static final String PKG=SvcBridge.class.getName().substring(0,SvcBridge.class.getName().lastIndexOf('.'));
  static String lastErr="";

  static Object call(String cls,String method) throws Exception {
    return Class.forName(PKG+"."+cls).getMethod(method).invoke(null);
  }
  /** ok / wait(서비스 미연결) / refused(연결됐는데 거절) / none(이 판에 없음) / err(예외) */
  static String pwrOpen(){
    try{ Object r=call("PowerService","open"); if(r instanceof String) return (String)r; lastErr="type"; return "err"; }
    catch(ClassNotFoundException e){ return "none"; }
    catch(Throwable e){ lastErr=e.getClass().getSimpleName(); android.util.Log.w("NVPwr","pwrOpen "+lastErr); return "err"; }
  }
  static boolean pwrConnected(){
    try{ return Boolean.TRUE.equals(call("PowerService","connected")); }catch(Throwable e){ lastErr=e.getClass().getSimpleName(); return false; }
  }
  /** ok / no(서비스 미연결·거절) / none(이 판에 없음) / err */
  static String lock(){
    try{ return Boolean.TRUE.equals(call("LockService","lock"))?"ok":"no"; }
    catch(ClassNotFoundException e){ return "none"; }
    catch(Throwable e){ lastErr=e.getClass().getSimpleName(); android.util.Log.w("NVPwr","lock "+lastErr); return "err"; }
  }
  static boolean recents(){
    try{ return Boolean.TRUE.equals(call("LockService","recents")); }catch(Throwable e){ lastErr=e.getClass().getSimpleName(); return false; }
  }
}
