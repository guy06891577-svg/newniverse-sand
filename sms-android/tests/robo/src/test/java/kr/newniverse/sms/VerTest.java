package kr.newniverse.sms;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class VerTest {
  @Test public void label(){ assertEquals("버전 v15 (15)", Nv.verLabel("15-test", 15)); }
  @Test public void empty(){ assertEquals("버전 확인 안 됨", Nv.verLabel(null, 1)); }
}
