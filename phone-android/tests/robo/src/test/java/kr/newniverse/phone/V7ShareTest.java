package kr.newniverse.phone;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.provider.Settings;
import android.os.Parcelable;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** v7 화면 보내기: 보안 화면 판별 · 그림 도구 · 공유 시트 인텐트. 기존 메모·차단·명함 코드는 건드리지 않음 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class V7ShareTest {

  Bitmap solid(int w,int h,int color){
    Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    b.eraseColor(color); return b;
  }

  @Test public void allBlackIsSecure(){ assertTrue(ShareLogic.isSecureBlack(solid(100,200,0xFF000000))); }
  @Test public void nearlyAllBlackIsSecure(){
    Bitmap b=solid(96,96,0xFF000000); b.setPixel(0,0,0xFF010101); b.setPixel(10,10,0xFF020000);
    assertTrue(ShareLogic.isSecureBlack(b));
  }
  @Test public void normalScreenIsNotSecure(){
    Bitmap b=solid(120,200,0xFF2A2A40);
    for(int y=0;y<200;y+=4) for(int x=0;x<120;x+=4) b.setPixel(x,y,0xFF6FD3FF);
    assertFalse(ShareLogic.isSecureBlack(b));
  }
  @Test public void nullOrTinyIsSecure(){
    assertTrue(ShareLogic.isSecureBlack(null));
    assertTrue(ShareLogic.isSecureBlack(solid(1,1,0xFFFFFFFF)));
  }

  @Test public void downscaleKeepsAspectAndCapsSide(){
    Bitmap b=solid(2000,1000,0xFF112233);
    Bitmap n=ShareLogic.downscale(b,1080);
    assertEquals(1080,n.getWidth());
    assertEquals(540,n.getHeight());
  }
  @Test public void downscaleLeavesSmallAlone(){
    Bitmap b=solid(80,60,0xFF112233);
    assertSame(b,ShareLogic.downscale(b,1080));
  }

  @Test public void savePngRoundtrip(){
    Application app=RuntimeEnvironment.getApplication();
    File f=new File(app.getCacheDir(),"share-test.png");
    Bitmap b=solid(40,30,0xFF6FD3FF);
    assertTrue(ShareLogic.savePng(b,f));
    assertTrue(f.length()>20);
    Bitmap r=BitmapFactory.decodeFile(f.getAbsolutePath());
    assertEquals(40,r.getWidth()); assertEquals(30,r.getHeight());
    assertEquals(0xFF6FD3FF,r.getPixel(0,0));
    f.delete();
  }

  @Test public void blurRectChangesRegionOnly(){
    Bitmap b=solid(80,80,0xFFFF00FF);
    // checker so scale-down blur actually changes values
    for(int y=0;y<80;y++) for(int x=0;x<80;x++) b.setPixel(x,y,((x/4+y/4)%2==0)?0xFFFFFFFF:0xFF000000);
    int out=b.getPixel(2,2);
    ShareLogic.blurRect(b,new Rect(0,0,40,40));
    boolean changed=false;
    for(int y=0;y<40&&!changed;y++) for(int x=0;x<40;x++) if(b.getPixel(x,y)!=(((x/4+y/4)%2==0)?0xFFFFFFFF:0xFF000000)) changed=true;
    assertTrue("가리기 영역이 바뀌어야 함",changed);
    int edge=b.getPixel(70,70);
    assertTrue("영역 밖은 그대로",edge==0xFFFFFFFF||edge==0xFF000000);
  }

  @Test public void arrowAndCircleDrawDoNotThrow(){
    Bitmap b=solid(200,200,0xFF101018);
    Canvas c=new Canvas(b);
    ShareLogic.drawArrow(c,20,20,160,80,8,0xFF6FD3FF);
    ShareLogic.drawCircle(c,new RectF(40,100,160,180),8,0xFF8F6BFF);
    ShareLogic.drawCircle(c,new RectF(0,0,1,1),8,0xFF8F6BFF); // 너무 작은 원은 그냥 넘어감
    assertEquals(200,b.getWidth());
    Paint p=ShareLogic.strokePaint(8,0xFF6FD3FF);
    assertEquals(8f,p.getStrokeWidth(),0.01f);
    assertEquals(0xFF6FD3FF,p.getColor());
  }

  @Test public void chooserIsSendPngWithStream(){
    Application app=RuntimeEnvironment.getApplication();
    Uri u=SharePhotoProvider.URI;
    Intent ch=ShareLogic.chooser(app,u);
    assertEquals(Intent.ACTION_CHOOSER,ch.getAction());
    Intent send=ch.getParcelableExtra(Intent.EXTRA_INTENT);
    assertNotNull(send);
    assertEquals(Intent.ACTION_SEND,send.getAction());
    assertEquals(ShareLogic.MIME,send.getType());
    assertEquals(u,send.getParcelableExtra(Intent.EXTRA_STREAM));
    assertTrue((send.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
    assertNotNull(send.getClipData());
    // 현재 문자 앱은 image/png 를 안 받으므로 추천 칸은 비어 있음
    Parcelable[] extra=ch.getParcelableArrayExtra(Intent.EXTRA_INITIAL_INTENTS);
    assertTrue(extra==null||extra.length==0);
    assertFalse(ShareLogic.smsHandlesImage(app));
  }

  @Test public void versionIs11(){ assertEquals("11-test",Nv.VER); assertEquals(11,Nv.VC); }
  @Test public void verLabelFromNameAndCode(){ assertEquals("버전 v11 (11)",Nv.verLabel("11-test",11)); }

  @Test public void penOpDrawsWithoutThrowing(){
    Bitmap b=solid(200,200,0xFF101018);
    android.graphics.Path path=new android.graphics.Path();
    path.moveTo(20,20); path.lineTo(80,40); path.lineTo(120,120);
    new ShareDrawView.PenOp(path).apply(b,new Canvas(b));
    assertEquals(200,b.getWidth());
    assertEquals(ShareDrawView.PEN,4);
    assertEquals(ShareDrawView.ARROW,1);
  }

  @Test public void overlayHelperMatchesCanDrawOverlays(){
    Application app=RuntimeEnvironment.getApplication();
    assertEquals(Settings.canDrawOverlays(app), ShareShotBubble.canShow(app));
  }

}
