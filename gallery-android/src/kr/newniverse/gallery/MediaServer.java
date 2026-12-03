package kr.newniverse.gallery;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.LruCache;
import android.util.Size;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 화면(WebView)이 쓰는 가짜 주소 https://nvmedia.invalid/ 를 사진으로 바꿔 줘요. 인터넷은 쓰지 않아요.
 *   /t/<종류>/<id>?s=<크기>  작은 그림(MediaStore 썸네일, 폰이 만들어 둔 것을 씀)
 *   /f/<종류>/<id>           크게 보기(너무 큰 사진·HEIC 등은 줄여서 JPEG로)
 *   /x/<번호>                다른 앱이 열어 준 사진(content://…)
 */
final class MediaServer {
  static final String HOST="nvmedia.invalid";
  static final int FULL_MAX_PX=4096, ORIGINAL_MAX_MP=24;
  final Context c;
  final ContentResolver cr;
  /** 작은 그림 캐시(압축된 바이트) 약 24MB */
  final LruCache<String,byte[]> cache=new LruCache<String,byte[]>(24*1024*1024){ @Override protected int sizeOf(String k,byte[] v){ return v.length; } };
  final Map<String,Uri> ext=new LinkedHashMap<String,Uri>(){ @Override protected boolean removeEldestEntry(Map.Entry<String,Uri> e){ return size()>12; } };
  int extSeq=0;

  MediaServer(Context c){ this.c=c; this.cr=c.getContentResolver(); }

  synchronized String register(Uri u){ String t=String.valueOf(++extSeq); ext.put(t,u); return t; }
  synchronized Uri external(String t){ return ext.get(t); }
  void clearCache(){ cache.evictAll(); }

  private static WebResourceResponse empty(int code,String why){
    HashMap<String,String> h=new HashMap<>(); h.put("Cache-Control","no-store");
    return new WebResourceResponse("text/plain","utf-8",code,why,h,new ByteArrayInputStream(new byte[0]));
  }
  private static WebResourceResponse bytes(String mime,byte[] b,boolean cacheable){
    HashMap<String,String> h=new HashMap<>(); h.put("Cache-Control",cacheable?"private, max-age=600":"no-store");
    return new WebResourceResponse(mime,null,200,"OK",h,new ByteArrayInputStream(b));
  }

  /** 우리 가짜 주소가 아니면 null(그대로 둠). 인터넷 권한이 없어서 밖으로 나가는 일은 없어요. */
  WebResourceResponse handle(WebResourceRequest r){
    try{
      Uri u=r.getUrl();
      if(!HOST.equals(u.getHost())) return null;
      if(!"GET".equalsIgnoreCase(r.getMethod())) return empty(405,"Method Not Allowed");
      java.util.List<String> seg=u.getPathSegments();
      if(seg.size()==3&&("t".equals(seg.get(0))||"f".equals(seg.get(0)))){
        int kind=Integer.parseInt(seg.get(1)); long id=Long.parseLong(seg.get(2));
        if(kind!=MediaData.IMG&&kind!=MediaData.VID) return empty(404,"Not Found");
        Uri mu=MediaData.uri(kind,id);
        if("t".equals(seg.get(0))){
          int s=256; try{ s=Integer.parseInt(u.getQueryParameter("s")); }catch(Exception e){}
          return thumb(mu,Math.max(96,Math.min(s,1024)),kind+"/"+id);
        }
        if(kind==MediaData.VID) return empty(404,"Not Found");
        return full(mu);
      }
      if(seg.size()==2&&"x".equals(seg.get(0))){
        Uri eu=external(seg.get(1)); if(eu==null) return empty(404,"Not Found");
        return full(eu);
      }
    }catch(Exception e){ return empty(404,"Not Found"); }
    return empty(404,"Not Found");
  }

  WebResourceResponse thumb(Uri mu,int s,String key){
    String k=key+"@"+s;
    byte[] b=cache.get(k);
    if(b==null){
      try{
        Bitmap bm=null;
        try{ bm=cr.loadThumbnail(mu,new Size(s,s),null); }catch(Exception e){}
        if(bm==null&&mu.toString().contains("/images/")) bm=decodeScaled(mu,s);
        if(bm==null) return empty(404,"Not Found");
        ByteArrayOutputStream o=new ByteArrayOutputStream(24*1024);
        bm.compress(Bitmap.CompressFormat.WEBP_LOSSY,80,o); bm.recycle();
        b=o.toByteArray(); cache.put(k,b);
      }catch(Exception e){ return empty(404,"Not Found"); }
    }
    return bytes("image/webp",b,true);
  }

  Bitmap decodeScaled(Uri u,int maxSide){
    try{
      return ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr,u),(d,info,src)->{
        Size sz=info.getSize(); int m=Math.max(sz.getWidth(),sz.getHeight());
        if(m>maxSide){ float f=maxSide/(float)m; d.setTargetSize(Math.max(1,Math.round(sz.getWidth()*f)),Math.max(1,Math.round(sz.getHeight()*f))); }
        d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      });
    }catch(Throwable t){ return null; }
  }

  static boolean webSafe(String m){
    if(m==null) return false;
    switch(m.toLowerCase(java.util.Locale.ROOT)){ case "image/jpeg": case "image/jpg": case "image/png": case "image/webp": case "image/gif": case "image/bmp": return true; default: return false; }
  }

  /** 크게 보기: 보통은 원본 그대로, 2400만 화소가 넘거나 WebView가 못 읽는 모양이면 줄여서 JPEG로 */
  WebResourceResponse full(Uri u){
    String mime=null; try{ mime=cr.getType(u); }catch(Exception e){}
    long px=0;
    try(InputStream is=cr.openInputStream(u)){
      BitmapFactory.Options o=new BitmapFactory.Options(); o.inJustDecodeBounds=true; BitmapFactory.decodeStream(is,null,o);
      if(o.outWidth>0&&o.outHeight>0) px=(long)o.outWidth*o.outHeight;
      if(mime==null||mime.isEmpty()) mime=o.outMimeType;
    }catch(Exception e){ return empty(404,"Not Found"); }
    boolean orig=webSafe(mime)&&(px<=0||px<=ORIGINAL_MAX_MP*1_000_000L);
    try{
      if(orig){
        InputStream is=cr.openInputStream(u); if(is==null) return empty(404,"Not Found");
        HashMap<String,String> h=new HashMap<>(); h.put("Cache-Control","no-store");
        return new WebResourceResponse(mime,null,200,"OK",h,is);
      }
      Bitmap bm=decodeScaled(u,FULL_MAX_PX);
      if(bm==null) return empty(404,"Not Found");
      ByteArrayOutputStream o=new ByteArrayOutputStream(1<<20);
      bm.compress(Bitmap.CompressFormat.JPEG,92,o); bm.recycle();
      return bytes("image/jpeg",o.toByteArray(),false);
    }catch(Throwable t){ return empty(404,"Not Found"); }
  }
}
