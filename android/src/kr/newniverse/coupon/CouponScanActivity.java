package kr.newniverse.coupon;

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
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 쿠폰 사진에서 바코드와 유효기간·상품명을 읽는 화면.
 * 별도 프로세스(:ocr)에서 돌아가서, 인식 중 메모리 사용이나 오류가 런처 홈 화면에 영향을 주지 않아요.
 * 앱 안 번들 모델(ML Kit 바코드 + 한국어 글자 읽기)만 쓰며 인터넷을 쓰지 않아요.
 */
public class CouponScanActivity extends Activity {
  public static final String EXTRA_PATH = "path";
  public static final String RES_BARCODE = "barcode";
  public static final String RES_FORMAT = "format";
  public static final String RES_TITLE = "title";
  public static final String RES_EXPIRY = "expiry";
  public static final String RES_AMBIG = "ambiguous";
  public static final String RES_ERR = "err";

  boolean started;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    started = b != null && b.getBoolean("started");
    float d = getResources().getDisplayMetrics().density;
    FrameLayout root = new FrameLayout(this);
    TextView msg = new TextView(this);
    msg.setText("쿠폰 읽는 중…");
    msg.setTextColor(0xFFEFF3FF);
    msg.setTextSize(16);
    int px = Math.round(24 * d), py = Math.round(16 * d);
    msg.setPadding(px, py, px, py);
    GradientDrawable g = new GradientDrawable();
    g.setCornerRadius(24 * d);
    g.setColor(0xDD13182E);
    g.setStroke(Math.max(1, Math.round(1.2f * d)), 0x6680B8FF);
    msg.setBackground(g);
    root.addView(msg, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
    setContentView(root);
    if(!started){
      started = true;
      runScan();
    }
  }

  @Override protected void onSaveInstanceState(Bundle o){
    super.onSaveInstanceState(o);
    o.putBoolean("started", started);
  }

  void runScan(){
    final String path = getIntent().getStringExtra(EXTRA_PATH);
    if(path == null || path.isEmpty() || !new File(path).exists()){
      finishErr("nofile");
      return;
    }
    new Thread(() -> {
      Bitmap bm = null;
      try{
        bm = decodeFile(path, 2200);
        if(bm == null){
          runOnUiThread(() -> finishErr("decode"));
          return;
        }
        MlKitContext.initializeIfNeeded(getApplicationContext());
        InputImage img = InputImage.fromBitmap(bm, 0);

        // 1) 바코드 읽기 (CODE_128, EAN_13, EAN_8, CODE_39, ITF, QR_CODE, DATA_MATRIX)
        String code = "";
        int fmt = 0;
        BarcodeScannerOptions opts = new BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX)
            .build();
        BarcodeScanner bs = BarcodeScanning.getClient(opts);
        try{
          List<Barcode> found = Tasks.await(bs.process(img), 15000, TimeUnit.MILLISECONDS);
          if(found != null){
            // 1D 바코드(기프티콘 주 바코드)가 있으면 우선, 없으면 QR/DataMatrix
            Barcode pick = null;
            for(Barcode bc : found){
              String v = bc.getRawValue();
              if(v == null || v.trim().isEmpty()) v = bc.getDisplayValue();
              if(v == null || v.trim().isEmpty()) continue;
              if(pick == null) pick = bc;
              else if(is1D(bc.getFormat()) && !is1D(pick.getFormat())) pick = bc;
            }
            if(pick != null){
              String v = pick.getRawValue();
              if(v == null || v.trim().isEmpty()) v = pick.getDisplayValue();
              code = v == null ? "" : v.trim();
              fmt = pick.getFormat();
            }
          }
        }catch(Throwable ignored){
        }finally{
          try{ bs.close(); }catch(Exception ignored){}
        }

        // 2) 한국어 글자 읽기 (유효기간 · 상품명)
        List<CouponParser.Line> lines = new ArrayList<>();
        TextRecognizer tr = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
        try{
          Text t = Tasks.await(tr.process(img), 20000, TimeUnit.MILLISECONDS);
          if(t != null){
            for(Text.TextBlock blk : t.getTextBlocks()){
              for(Text.Line ln : blk.getLines()){
                String s = ln.getText();
                if(s == null || s.trim().isEmpty()) continue;
                Rect r = ln.getBoundingBox();
                lines.add(new CouponParser.Line(s.trim(), r == null ? 0 : r.height(), r == null ? 0 : r.top, r == null ? 0 : r.left));
              }
            }
          }
        }catch(Throwable ignored){
        }finally{
          try{ tr.close(); }catch(Exception ignored){}
        }

        CouponParser.Parsed parsed = CouponParser.parse(lines);
        final String fCode = code;
        final int fFmt = fmt;
        runOnUiThread(() -> {
          Intent res = new Intent();
          res.putExtra(RES_BARCODE, fCode);
          res.putExtra(RES_FORMAT, fFmt);
          res.putExtra(RES_TITLE, parsed.title);
          res.putExtra(RES_EXPIRY, parsed.expiry);
          res.putExtra(RES_AMBIG, parsed.ambiguous);
          setResult(RESULT_OK, res);
          finish();
        });
      }catch(Throwable e){
        runOnUiThread(() -> finishErr("scan"));
      }finally{
        if(bm != null) bm.recycle();
      }
    }, "nv-coupon-ocr").start();
  }

  static boolean is1D(int fmt){
    return fmt == Barcode.FORMAT_CODE_128 || fmt == Barcode.FORMAT_EAN_13 || fmt == Barcode.FORMAT_EAN_8
        || fmt == Barcode.FORMAT_CODE_39 || fmt == Barcode.FORMAT_ITF;
  }

  static Bitmap decodeFile(String path, int max){
    BitmapFactory.Options o = new BitmapFactory.Options();
    o.inJustDecodeBounds = true;
    BitmapFactory.decodeFile(path, o);
    if(o.outWidth <= 0 || o.outHeight <= 0) return null;
    int s = 1;
    while(Math.max(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2;
    BitmapFactory.Options d = new BitmapFactory.Options();
    d.inSampleSize = s;
    d.inPreferredConfig = Bitmap.Config.ARGB_8888;
    return BitmapFactory.decodeFile(path, d);
  }

  void finishErr(String err){
    Intent res = new Intent();
    res.putExtra(RES_ERR, err);
    setResult(RESULT_CANCELED, res);
    finish();
  }
}
