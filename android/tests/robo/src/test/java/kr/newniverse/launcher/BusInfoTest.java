package kr.newniverse.launcher;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** v51: 버스 질문용 주소는 정해진 모양으로만 만들어지는지 (아무 주소나 부르는 통로가 되지 않게) */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class BusInfoTest {
  static final String EK = "TESTKEY";

  @Test public void bisNeedsNoKeyAndOnlyDigits() {
    assertFalse(BusInfo.needsKey("bis"));
    assertEquals("https://bus.andong.go.kr/m01/s04.do?i=354000408&tab=2", BusInfo.url("bis", "354000408", "", ""));
    assertNull(BusInfo.url("bis", "ADB354000408", "", ""));
    assertNull(BusInfo.url("bis", "123", "", ""));
    assertNull(BusInfo.url("bis", "354000408&x=1", "", ""));
    assertNull(BusInfo.url("bis", "../../etc", "", ""));
  }

  @Test public void bisRouteSeqNeedsNoKeyAndOnlyDigits() {
    assertFalse(BusInfo.needsKey("bisr"));
    assertEquals("https://bus.andong.go.kr/m01/s04.do?i=354300279&tab=4", BusInfo.url("bisr", "354300279", "", ""));
    assertNull(BusInfo.url("bisr", "ADB354300279", "", ""));
    assertNull(BusInfo.url("bisr", "354300279&tab=1", "", ""));
  }

  @Test public void routeNeedsKeyAndSafeIds() {
    assertTrue(BusInfo.needsKey("route"));
    String u = BusInfo.url("route", "37040", "ADB354300279", EK);
    assertNotNull(u);
    assertTrue(u.startsWith("https://apis.data.go.kr/1613000/BusRouteInfoInqireService/getRouteAcctoThrghSttnList?"));
    assertTrue(u.contains("cityCode=37040") && u.contains("routeId=ADB354300279"));
    assertNull(BusInfo.url("route", "37040", "ADB354300279", ""));
    assertNull(BusInfo.url("route", "37040", "a b", EK));
    assertNull(BusInfo.url("route", "37040", "x&serviceKey=y", EK));
  }

  @Test public void oldOpsUnchangedAndUnknownRejected() {
    assertTrue(BusInfo.url("near", "36.5", "128.7", EK).contains("getCrdntPrxmtSttnList"));
    assertTrue(BusInfo.url("arr", "37040", "ADB354000408", EK).contains("getSttnAcctoArvlPrearngeInfoList"));
    assertNull(BusInfo.url("near", "36.5", "128.7", ""));
    assertNull(BusInfo.url("evil", "1", "2", EK));
    assertNull(BusInfo.url(null, "1", "2", EK));
  }
}
