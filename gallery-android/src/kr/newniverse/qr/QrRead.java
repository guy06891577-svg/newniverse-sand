package kr.newniverse.qr;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.Image;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.sdkinternal.MlKitContext;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** QR 읽기: 앱 안에 들어 있는 ML Kit 바코드 모델(번들)로 폰 안에서만 읽어요. 인터넷은 쓰지 않아요. */
public final class QrRead {
  private QrRead(){}
  static volatile BarcodeScanner scanner;

  public static synchronized BarcodeScanner scanner(Context c){
    if(scanner==null){
      MlKitContext.initializeIfNeeded(c.getApplicationContext());
      scanner=BarcodeScanning.getClient(new BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build());
    }
    return scanner;
  }

  static List<String> pick(List<Barcode> bs){
    LinkedHashSet<String> out=new LinkedHashSet<>();
    if(bs!=null) for(Barcode b:bs){
      if(b.getFormat()!=Barcode.FORMAT_QR_CODE) continue;
      String v=b.getRawValue(); if(v==null||v.isEmpty()) v=b.getDisplayValue();
      if(v!=null&&!v.isEmpty()) out.add(v);
    }
    return new ArrayList<>(out);
  }

  /** 사진 한 장에서 QR 찾기 (같은 내용은 한 번만). 오류면 예외 */
  public static List<String> fromBitmap(Context c,Bitmap bm,long timeoutMs) throws Exception {
    return pick(Tasks.await(scanner(c).process(InputImage.fromBitmap(bm,0)),timeoutMs,TimeUnit.MILLISECONDS));
  }

  /** 카메라 미리보기 한 장 (부르는 쪽에서 기다리지 않고 Task 로 받음) */
  public static com.google.android.gms.tasks.Task<List<String>> fromImage(Context c,Image img,int rotation){
    return scanner(c).process(InputImage.fromMediaImage(img,rotation)).continueWith(t->pick(t.getResult()));
  }

  public static String jsonArray(List<String> l){
    StringBuilder b=new StringBuilder("[");
    for(int i=0;i<l.size();i++){ if(i>0) b.append(','); b.append(QrParse.q(l.get(i))); }
    return b.append(']').toString();
  }
}
