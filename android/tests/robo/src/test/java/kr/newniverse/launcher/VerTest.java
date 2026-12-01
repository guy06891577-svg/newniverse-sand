package kr.newniverse.launcher;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** 설정 화면 아래 줄: versionName·versionCode 표시 형식 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class VerTest {
  @Test public void plusEdition(){ assertEquals("버전 v53 (57) · 추가판", Ver.verLabel("53-test-plus", 57)); }
  @Test public void basicEdition(){ assertEquals("버전 v53 (57) · 기본판", Ver.verLabel("53-test-basic", 57)); }
  @Test public void plainTest(){ assertEquals("버전 v14 (14)", Ver.verLabel("14-test", 14)); }
  @Test public void oldZeroDot(){ assertEquals("버전 v46 (47) · 기본판", Ver.verLabel("0.46-basic", 47)); }
  @Test public void emptyIsHonest(){ assertEquals("버전 확인 안 됨", Ver.verLabel("", 0)); assertEquals("버전 확인 안 됨", Ver.verLabel(null, 0)); }
}
