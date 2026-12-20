package kr.newniverse.sched;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.sdkinternal.MlKitContext;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import java.io.File;
import java.util.concurrent.TimeUnit;

/**
 * v63 안내문·청첩장·알림장 사진 글자 읽기(:ocr 별도 프로세스 격리).
 * v62 쿠폰함에 이미 포함된 ML Kit 한국어 OCR(16.0.1)을 그대로 재활용해 앱 용량 증가 0.
 */
public class SchedScanActivity extends Activity {
  public static final String EXTRA_PATH = "path";
  public static final String EXTRA_OCR_TEXT = "ocr_text";
  public static final String EXTRA_ERR = "err";
  private boolean started = false;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    started = b != null && b.getBoolean("started");
    float d = getResources().getDisplayMetrics().density;
    FrameLayout root = new FrameLayout(this);
    TextView msg = new TextView(this);
    msg.setText("일정 글자 읽는 중…");
    msg.setTextColor(0xFFEFF3FF);
    msg.setTextSize(16);
    int px = Math.round(24 * d), py = Math.round(16 * d);
    msg.setPadding(px, py, px, py);
    GradientDrawable g = new GradientDrawable();
    g.setCornerRadius(24 * d);
    g.setColor(0xDD13182E);
    g.setStroke(Math.max(1, Math.round(1.2f * d)), 0x667FE7FF);
    msg.setBackground(g);
    root.addView(msg, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    setContentView(root);
    if(!started){
      started = true;
      runOcr();
    }
  }

  @Override protected void onSaveInstanceState(Bundle o){
    super.onSaveInstanceState(o);
    o.putBoolean("started", started);
  }

  private void runOcr(){
    final String path = getIntent().getStringExtra(EXTRA_PATH);
    if(path == null || path.isEmpty() || !new File(path).exists()){
      finishErr("nofile");
      return;
    }
    new Thread(() -> {
      Bitmap bm = null;
      try {
        bm = decodeFile(path, 2200);
        if(bm == null){
          runOnUiThread(() -> finishErr("decode"));
          return;
        }
        MlKitContext.initializeIfNeeded(getApplicationContext());
        InputImage img = InputImage.fromBitmap(bm, 0);
        TextRecognizer tr = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
        StringBuilder sb = new StringBuilder();
        try {
          Text t = Tasks.await(tr.process(img), 20000, TimeUnit.MILLISECONDS);
          if(t != null){
            for(Text.TextBlock blk : t.getTextBlocks()){
              for(Text.Line ln : blk.getLines()){
                String s = ln.getText();
                if(s != null && !s.trim().isEmpty()){
                  if(sb.length() > 0) sb.append("\n");
                  sb.append(s.trim());
                }
              }
            }
          }
        } finally {
          try { tr.close(); } catch(Exception ignored){}
        }
        final String outText = sb.toString();
        runOnUiThread(() -> {
          Intent res = new Intent();
          res.putExtra(EXTRA_OCR_TEXT, outText);
          setResult(RESULT_OK, res);
          finish();
          overridePendingTransition(0, 0);
        });
      } catch(Throwable e){
        final String msg = e.getClass().getSimpleName();
        runOnUiThread(() -> finishErr(msg));
      } finally {
        if(bm != null) try { bm.recycle(); } catch(Exception ignored){}
      }
    }).start();
  }

  private void finishErr(String err){
    Intent res = new Intent();
    res.putExtra(EXTRA_ERR, err == null ? "err" : err);
    setResult(RESULT_CANCELED, res);
    finish();
    overridePendingTransition(0, 0);
  }

  private static Bitmap decodeFile(String path, int maxDim){
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    BitmapFactory.decodeFile(path, o);
    if(o.outWidth <= 0 || o.outHeight <= 0) return null;
    int s = 1;
    while(o.outWidth / s > maxDim || o.outHeight / s > maxDim) s *= 2;
    BitmapFactory.Options o2 = new BitmapFactory.Options();
    o2.inSampleSize = s;
    return BitmapFactory.decodeFile(path, o2);
  }
}
