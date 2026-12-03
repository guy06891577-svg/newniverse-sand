package kr.newniverse.gallery;

import android.app.Activity;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** 에뮬레이터(안드로이드 14)에서 MediaData·MediaServer를 실제 MediaStore로 시험해요. 결과는 logcat 태그 NVGALTEST */
public class TestActivity extends Activity {
  static final String T="NVGALTEST";
  int pass=0, fail=0;
  void ok(String name,boolean v,String extra){ if(v) pass++; else fail++; Log.i(T,(v?"PASS ":"FAIL ")+name+(v?"":"  "+extra)); }

  static class Req implements WebResourceRequest {
    final Uri u; Req(String s){ u=Uri.parse(s); }
    public Uri getUrl(){ return u; } public boolean isForMainFrame(){ return false; } public boolean isRedirect(){ return false; }
    public boolean hasGesture(){ return false; } public String getMethod(){ return "GET"; } public Map<String,String> getRequestHeaders(){ return new HashMap<>(); }
  }
  static byte[] read(WebResourceResponse r) throws Exception {
    InputStream is=r.getData(); ByteArrayOutputStream o=new ByteArrayOutputStream(); byte[] b=new byte[65536]; int n; while((n=is.read(b))>0) o.write(b,0,n); is.close(); return o.toByteArray();
  }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    new Thread(this::run).start();
  }

  void run(){
    try{
      Log.i(T,"permState="+MediaData.permState(this));
      ok("권한 허용됨(full)","full".equals(MediaData.permState(this)),MediaData.permState(this));
      for(Uri qu:new Uri[]{android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,android.provider.MediaStore.Files.getContentUri("external"),android.provider.MediaStore.Images.Media.getContentUri("external_primary")}){
        try(android.database.Cursor c=getContentResolver().query(qu,new String[]{"_id","_display_name","volume_name","owner_package_name","is_pending","is_trashed"},null,null,null)){
          StringBuilder sb=new StringBuilder(); if(c!=null) while(c.moveToNext()) sb.append(c.getString(1)).append('/').append(c.getString(2)).append('/').append(c.getString(3)).append(';');
          Log.i(T,"DBG "+qu+" n="+(c==null?-1:c.getCount())+" "+sb);
        }catch(Exception e){ Log.i(T,"DBG "+qu+" EXC "+e); }
      }
      MediaData d=new MediaData(this);
      long t0=System.nanoTime();
      JSONObject o=new JSONObject(d.list());
      Log.i(T,"list ms="+(System.nanoTime()-t0)/1000000+" n="+o.getInt("n"));
      JSONArray items=o.getJSONArray("i"), bk=o.getJSONArray("b");
      ok("목록에 시험 파일이 모두 있음(≥9)",items.length()>=9,"n="+items.length());
      // 최신순
      boolean desc=true; for(int i=1;i<items.length();i++) if(items.getJSONArray(i-1).getLong(2)<items.getJSONArray(i).getLong(2)) desc=false;
      ok("최신순 정렬",desc,"");
      StringBuilder bn=new StringBuilder(); for(int i=0;i<bk.length();i++) bn.append(bk.getJSONArray(i).getString(1)).append('|');
      Log.i(T,"buckets="+bn);
      ok("폴더 이름이 한국어(카메라·스크린샷·다운로드)",bn.indexOf("카메라")>=0&&bn.indexOf("스크린샷")>=0&&bn.indexOf("다운로드")>=0,bn.toString());
      int vids=0, imgs=0; long firstVid=-1, firstImg=-1;
      for(int i=0;i<items.length();i++){ JSONArray r=items.getJSONArray(i); if(r.getInt(1)==3){ vids++; if(firstVid<0) firstVid=r.getLong(0); } else { imgs++; if(firstImg<0) firstImg=r.getLong(0); } }
      ok("사진·동영상이 둘 다 있음",vids>=1&&imgs>=6,"v="+vids+" i="+imgs);
      // 영상 길이
      boolean durOk=false; for(int i=0;i<items.length();i++){ JSONArray r=items.getJSONArray(i); if(r.getInt(1)==3&&r.getLong(4)>=4&&r.getLong(4)<=6) durOk=true; }
      ok("영상 길이(초) 읽음",durOk,"");
      // 2026년 이전 날짜 파일(오래된 것)이 뒤에, 날짜가 있음
      long last=items.getJSONArray(items.length()-1).getLong(2); ok("가장 오래된 시각이 0이 아님",last>1000000000L,"last="+last);

      MediaServer s=new MediaServer(this);
      int thumbOk=0, thumbTot=0, fullOk=0, fullTot=0;
      StringBuilder fails=new StringBuilder();
      for(int i=0;i<items.length();i++){
        JSONArray r=items.getJSONArray(i); long id=r.getLong(0); int kind=r.getInt(1);
        WebResourceResponse t=s.handle(new Req("https://nvmedia.invalid/t/"+kind+"/"+id+"?s=384")); thumbTot++;
        if(t!=null&&t.getStatusCode()==200){ byte[] bb=read(t); BitmapFactory.Options op=new BitmapFactory.Options(); op.inJustDecodeBounds=true; BitmapFactory.decodeByteArray(bb,0,bb.length,op);
          if("image/webp".equals(t.getMimeType())&&op.outWidth>0&&Math.max(op.outWidth,op.outHeight)<=700) thumbOk++; else fails.append("t").append(id).append(':').append(op.outWidth).append('x').append(op.outHeight).append(' '); }
        else fails.append("t").append(id).append(":").append(t==null?"null":t.getStatusCode()).append(' ');
        if(kind==1){
          fullTot++; long t1=System.nanoTime();
          WebResourceResponse f=s.handle(new Req("https://nvmedia.invalid/f/1/"+id));
          if(f!=null&&f.getStatusCode()==200){ byte[] bb=read(f); BitmapFactory.Options op=new BitmapFactory.Options(); op.inJustDecodeBounds=true; BitmapFactory.decodeByteArray(bb,0,bb.length,op);
            boolean web=op.outWidth>0&&Math.max(op.outWidth,op.outHeight)<=6200;
            Log.i(T,"full id="+id+" mime="+f.getMimeType()+" bytes="+bb.length+" dim="+op.outWidth+"x"+op.outHeight+" ms="+(System.nanoTime()-t1)/1000000);
            if(web&&(f.getMimeType().startsWith("image/"))) fullOk++; else fails.append("f").append(id).append(' ');
          } else fails.append("f").append(id).append(":").append(f==null?"null":f.getStatusCode()).append(' ');
        }
      }
      ok("모든 항목 썸네일(WEBP, ≤700px) "+thumbOk+"/"+thumbTot,thumbOk==thumbTot,fails.toString());
      ok("모든 사진 크게 보기 응답 "+fullOk+"/"+fullTot,fullOk==fullTot,fails.toString());
      // 영상 크게 보기(/f/3)는 404
      if(firstVid>0){ WebResourceResponse f=s.handle(new Req("https://nvmedia.invalid/f/3/"+firstVid)); ok("영상에는 /f/ 안 내줌(404)",f!=null&&f.getStatusCode()==404,""); }
      // 캐시: 두 번째 요청이 더 빠름
      long a1=System.nanoTime(); s.handle(new Req("https://nvmedia.invalid/t/1/"+firstImg+"?s=384")); long a2=System.nanoTime();
      s.cache.evictAll(); long b1=System.nanoTime(); read(s.handle(new Req("https://nvmedia.invalid/t/1/"+firstImg+"?s=384"))); long b2=System.nanoTime();
      Log.i(T,"thumb cached us="+(a2-a1)/1000+" uncached us="+(b2-b1)/1000);
      ok("캐시가 더 빠름",(a2-a1)<(b2-b1),(a2-a1)+" vs "+(b2-b1));
      // 남의 주소·잘못된 주소는 안 내줌
      ok("다른 주소는 건드리지 않음",s.handle(new Req("https://example.com/t/1/1"))==null,"");
      WebResourceResponse bad=s.handle(new Req("https://nvmedia.invalid/t/9/1")); ok("종류 이상하면 404",bad!=null&&bad.getStatusCode()==404,"");
      WebResourceResponse bad2=s.handle(new Req("https://nvmedia.invalid/t/1/99999999")); ok("없는 id면 404",bad2!=null&&bad2.getStatusCode()==404,"");
      WebResourceResponse bad3=s.handle(new Req("https://nvmedia.invalid/x/77")); ok("없는 번호표면 404",bad3!=null&&bad3.getStatusCode()==404,"");
      // 정보
      JSONObject inf=new JSONObject(d.info(1,firstImg)); ok("정보: 이름·크기·해상도",inf.optBoolean("ok")&&inf.optString("name").length()>0&&inf.optLong("size")>0&&inf.optInt("w")>0,inf.toString());
      Log.i(T,"info="+inf);
      JSONObject infv=new JSONObject(d.info(3,firstVid)); ok("정보: 영상 길이",infv.optBoolean("ok")&&infv.optLong("dur")>=4,infv.toString());
      // 열기 표(parse)
      ok("parse 목록",MediaData.parse("1:5,3:7,9:1,x").size()==2,"");
      // 외부 주소 번호표
      Uri any=MediaData.uri(1,firstImg); String tok=s.register(any); WebResourceResponse x=s.handle(new Req("https://nvmedia.invalid/x/"+tok)); ok("번호표로 사진 내줌",x!=null&&x.getStatusCode()==200&&read(x).length>1000,"");
    }catch(Throwable e){ Log.e(T,"EXC "+Log.getStackTraceString(e)); fail++; }
    Log.i(T,"DONE pass="+pass+" fail="+fail);
    runOnUiThread(this::finish);
  }
}
