package kr.newniverse.launcher;

import android.accessibilityservice.AccessibilityService;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** v49: 런처가 실제로 쓰는 반사 경로(Class.forName → getMethod → invoke)를 그대로 탄다. NVNative.pwrOpen 흉내가 아님. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class PwrBridgeTest {
  @After public void tearDown(){ PowerService.inst=null; PowerService.pendDialog=false; PowerService.testAct=null; LockService.inst=null; }

  @Test public void reflectionFindsPublicStaticMethods() throws Exception {
    for(String[] cm:new String[][]{{"PowerService","open"},{"PowerService","dialog"},{"PowerService","connected"},{"LockService","lock"},{"LockService","recents"}}){
      Method m=Class.forName(SvcBridge.PKG+"."+cm[0]).getMethod(cm[1]);   // v48까지 여기서 NoSuchMethodException
      assertTrue(cm[0]+"."+cm[1]+" public", Modifier.isPublic(m.getModifiers()));
      assertTrue(cm[0]+"."+cm[1]+" static", Modifier.isStatic(m.getModifiers()));
    }
    assertEquals("kr.newniverse.launcher", SvcBridge.PKG);
  }

  @Test public void notConnectedIsWaitNotErr(){
    assertEquals("wait", SvcBridge.pwrOpen());
    assertTrue("연결되면 바로 열도록 예약", PowerService.pendDialog);
    assertFalse(SvcBridge.pwrConnected());
  }

  @Test public void connectedOpensPowerDialog(){
    PowerService s=Robolectric.setupService(PowerService.class);
    PowerService.inst=s;
    assertTrue(SvcBridge.pwrConnected());
    assertEquals("ok", SvcBridge.pwrOpen());
    assertTrue(shadowOf(s).getGlobalActionsPerformed().contains(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG));
    assertFalse(PowerService.pendDialog);
  }

  @Test public void pendingOpensWhenServiceConnects(){
    assertEquals("wait", SvcBridge.pwrOpen());
    PowerService s=Robolectric.setupService(PowerService.class);
    s.onServiceConnected();
    ShadowLooper.shadowMainLooper().idle();
    assertTrue(shadowOf(s).getGlobalActionsPerformed().contains(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG));
  }

  @Test public void refusedWhenAndroidSaysNo(){
    PowerService.inst=Robolectric.setupService(PowerService.class);
    PowerService.testAct=(svc,a)->false;
    assertEquals("refused", SvcBridge.pwrOpen());
  }

  @Test public void exceptionIsErr(){
    PowerService.inst=Robolectric.setupService(PowerService.class);
    PowerService.testAct=(svc,a)->{ throw new IllegalStateException("x"); };
    assertEquals("err", SvcBridge.pwrOpen());
  }

  @Test public void borrowsLockServiceWhenOnlyItIsOn(){
    LockService l=Robolectric.setupService(LockService.class);
    LockService.inst=l;
    assertTrue(SvcBridge.pwrConnected());
    assertEquals("ok", SvcBridge.pwrOpen());
    assertTrue(shadowOf(l).getGlobalActionsPerformed().contains(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG));
  }

  @Test public void lockAndRecentsThroughReflection(){
    assertEquals("no", SvcBridge.lock());
    assertFalse(SvcBridge.recents());
    LockService l=Robolectric.setupService(LockService.class);
    LockService.inst=l;
    assertEquals("ok", SvcBridge.lock());
    assertTrue(SvcBridge.recents());
    assertTrue(shadowOf(l).getGlobalActionsPerformed().contains(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN));
    assertTrue(shadowOf(l).getGlobalActionsPerformed().contains(AccessibilityService.GLOBAL_ACTION_RECENTS));
  }

  @Test public void busNetReportsOnOrOff(){
    String n=BusInfo.net(org.robolectric.RuntimeEnvironment.getApplication());
    assertTrue(n, n.equals("on")||n.equals("off")||n.equals("unknown"));
  }
}
