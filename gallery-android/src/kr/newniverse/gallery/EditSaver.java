package kr.newniverse.gallery;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Size;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 빠른 편집 저장: 원본은 절대 건드리지 않고, 「사진/Newniverse」 폴더에 새 JPEG 사본을 만들어요.
 * 디코딩 때 EXIF 회전을 픽셀에 반영하고(그래서 사본에는 회전 표시가 필요 없어요), 긴 변 4096px·1200만 화소로 제한해요.
 */
final class EditSaver {
  static final String DIR=Environment.DIRECTORY_PICTURES+"/Newniverse";

  static EditEngine.Spec parse(String json) throws Exception {
    JSONObject o=new JSONObject(json);
    EditEngine.Spec s=new EditEngine.Spec();
    s.rot=((o.optInt("rot",0)%360)+360)%360; if(s.rot%90!=0) s.rot=0;
    JSONArray c=o.optJSONArray("crop");
    if(c!=null&&c.length()==4){ s.cx=c.getDouble(0); s.cy=c.getDouble(1); s.cw=c.getDouble(2); s.ch=c.getDouble(3); }
    s.bright=Math.max(-100,Math.min(100,o.optInt("bright",0)));
    JSONArray st=o.optJSONArray("strokes");
    if(st!=null) for(int i=0;i<st.length()&&i<400;i++){
      JSONObject k=st.getJSONObject(i); JSONArray p=k.getJSONArray("p");
      int n=Math.min(p.length(),4000)&~1; double[] pts=new double[n];
      for(int j=0;j<n;j++) pts[j]=EditEngine.clamp(p.getDouble(j),0,1);
      s.strokes.add(new EditEngine.Stroke(k.optInt("b",0)==1,EditEngine.clamp(k.optDouble("r",0.02),0.002,0.2),pts));
    }
    return s;
  }

  /** 새 사본의 MediaStore id를 돌려줘요 */
  static long save(Context c,Uri src,EditEngine.Spec spec) throws Exception {
    Bitmap out;
    try{ out=render(c,src,spec,1.0); }
    catch(OutOfMemoryError e){ System.gc(); out=render(c,src,spec,0.6); }  // 메모리가 모자라면 한 번 더 작게
    ContentResolver cr=c.getContentResolver();
    String name="NV_"+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date())+".jpg";
    ContentValues v=new ContentValues();
    v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
    v.put(MediaStore.MediaColumns.MIME_TYPE,"image/jpeg");
    v.put(MediaStore.MediaColumns.RELATIVE_PATH,DIR);
    v.put(MediaStore.MediaColumns.IS_PENDING,1);
    v.put(MediaStore.MediaColumns.DATE_TAKEN,System.currentTimeMillis());
    Uri dst=cr.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),v);
    if(dst==null){ out.recycle(); throw new IllegalStateException("insert"); }
    try{
      try(OutputStream os=cr.openOutputStream(dst,"w")){
        if(os==null||!out.compress(Bitmap.CompressFormat.JPEG,92,os)) throw new IllegalStateException("write");
      }
      ContentValues done=new ContentValues(); done.put(MediaStore.MediaColumns.IS_PENDING,0);
      cr.update(dst,done,null,null);
    }catch(Exception e){ try{ cr.delete(dst,null,null); }catch(Exception x){} throw e; }
    finally{ out.recycle(); }
    return ContentUris.parseId(dst);
  }

  static Bitmap render(Context c,Uri src,EditEngine.Spec spec,double extra) throws Exception {
    Bitmap bm=ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),src),(d,info,s)->{
      Size sz=info.getSize(); int[] t=EditEngine.fitSize(sz.getWidth(),sz.getHeight());
      int tw=Math.max(1,(int)(t[0]*extra)), th=Math.max(1,(int)(t[1]*extra));
      if(tw!=sz.getWidth()||th!=sz.getHeight()) d.setTargetSize(tw,th);
      d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    });
    int w=bm.getWidth(), h=bm.getHeight(); int[] px=new int[w*h];
    bm.getPixels(px,0,w,0,0,w,h); bm.recycle();
    EditEngine.Img r=EditEngine.apply(new EditEngine.Img(px,w,h),spec);
    Bitmap o=Bitmap.createBitmap(r.w,r.h,Bitmap.Config.ARGB_8888);
    o.setPixels(r.px,0,r.w,0,0,r.w,r.h); r.px=null;
    return o;
  }
}
