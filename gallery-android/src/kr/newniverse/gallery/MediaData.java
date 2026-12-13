package kr.newniverse.gallery;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;

/** MediaStore에서 사진·동영상 목록을 읽어요. 읽기만 하고, 지우기는 시스템 창(MediaStore.createDeleteRequest)에 맡겨요. */
final class MediaData {
  static final int IMG=MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE; // 1
  static final int VID=MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO; // 3
  final Context c;
  MediaData(Context c){ this.c=c; }

  /** none · partial(Android 14 일부만 허용) · full */
  static String permState(Context c){
    boolean img=c.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES)==PackageManager.PERMISSION_GRANTED;
    boolean vid=c.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO)==PackageManager.PERMISSION_GRANTED;
    boolean sel=c.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED;
    if(img||vid) return "full";
    if(sel) return "partial";
    return "none";
  }
  static boolean canRead(Context c){ return !"none".equals(permState(c)); }

  static Uri uri(int kind,long id){
    return ContentUris.withAppendedId(kind==VID?MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL):MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL),id);
  }

  /** 폴더 이름을 한국어로 */
  static String niceBucket(String n){
    if(n==null||n.trim().isEmpty()) return "기타";
    String k=n.trim();
    switch(k.toLowerCase(java.util.Locale.ROOT)){
      case "camera": return "카메라";
      case "screenshots": case "screenshot": return "스크린샷";
      case "download": case "downloads": return "다운로드";
      case "screen recordings": case "screenrecorder": case "screen recorder": return "화면 녹화";
      case "movies": return "영화";
      case "pictures": return "사진";
      case "dcim": return "DCIM";
      case "kakaotalk": return "카카오톡";
      case "documents": return "문서";
      case "newniverse": return "뉴니버스 편집";
      default: return k;
    }
  }

  /** {"n":개수,"b":[[폴더번호,"이름"],…],"i":[[id,종류(1사진·3영상),초(찍은 때),폴더칸,길이(초),분류(0일반·1캡처·2문서),"파일 이름"],…]} 최신순 */
  String list(){
    ArrayList<long[]> rows=new ArrayList<>(4096);
    ArrayList<String> names=new ArrayList<>(4096);
    ArrayList<String> rawB=new ArrayList<>();
    ArrayList<String> bnames=new ArrayList<>(); ArrayList<Long> bids=new ArrayList<>();
    HashMap<Long,Integer> bidx=new HashMap<>();
    ContentResolver cr=c.getContentResolver();
    Uri q=MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL);
    String[] proj={MediaStore.Files.FileColumns._ID,MediaStore.Files.FileColumns.MEDIA_TYPE,MediaStore.MediaColumns.DATE_TAKEN,MediaStore.MediaColumns.DATE_MODIFIED,
      MediaStore.MediaColumns.BUCKET_ID,MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,MediaStore.MediaColumns.DURATION,MediaStore.MediaColumns.SIZE,
      MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.WIDTH,MediaStore.MediaColumns.HEIGHT,MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.ORIENTATION};
    Bundle args=new Bundle();
    args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,MediaStore.Files.FileColumns.MEDIA_TYPE+" IN ("+IMG+","+VID+")");
    try(Cursor cu=cr.query(q,proj,args,null)){
      if(cu!=null) while(cu.moveToNext()){
        long id=cu.getLong(0); int kind=cu.getInt(1);
        if(kind!=IMG&&kind!=VID) continue;
        long taken=cu.isNull(2)?0:cu.getLong(2); long mod=cu.isNull(3)?0:cu.getLong(3);
        long ts=taken>0?taken/1000:mod; // 찍은 날이 없으면(다운로드 등) 파일이 바뀐 날
        long bid=cu.isNull(4)?0:cu.getLong(4);
        Integer bi=bidx.get(bid);
        String braw=cu.isNull(5)?null:cu.getString(5);
        if(bi==null){ bi=bnames.size(); bidx.put(bid,bi); bids.add(bid); bnames.add(niceBucket(braw)); rawB.add(braw); }
        long dur=kind==VID&&!cu.isNull(6)?Math.max(0,cu.getLong(6)/1000):0;
        String name=cu.isNull(8)?"":cu.getString(8);
        int w=cu.isNull(10)?0:cu.getInt(10), h=cu.isNull(11)?0:cu.getInt(11), ori=cu.isNull(13)?0:cu.getInt(13);
        if(ori==90||ori==270){ int t=w; w=h; h=t; }
        int cls=DocClassifier.classify(braw,cu.isNull(9)?"":cu.getString(9),name,cu.isNull(12)?"":cu.getString(12),w,h,kind==VID);
        rows.add(new long[]{id,kind,ts,bi,dur,cls,names.size()});
        names.add(name);
      }
    }
    Collections.sort(rows,(a,b)->a[2]!=b[2]?Long.compare(b[2],a[2]):Long.compare(b[0],a[0]));
    StringBuilder sb=new StringBuilder(rows.size()*28+256);
    sb.append("{\"n\":").append(rows.size()).append(",\"b\":[");
    for(int i=0;i<bnames.size();i++){ if(i>0) sb.append(','); sb.append('[').append(bids.get(i)).append(',').append(JSONObject.quote(bnames.get(i))).append(']'); }
    sb.append("],\"i\":[");
    boolean first=true;
    for(long[] r:rows){
      if(!first) sb.append(','); first=false;
      sb.append('[').append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3]).append(',').append(r[4]).append(',').append(r[5]).append(',').append(JSONObject.quote(names.get((int)r[6]))).append(']');
    }
    return sb.append("]}").toString();
  }

  /** 정보 창: 이름·크기·해상도·폴더 */
  String info(int kind,long id){
    JSONObject o=new JSONObject();
    try{
      Uri base=kind==VID?MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL):MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);
      String[] proj={MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.MIME_TYPE,MediaStore.MediaColumns.WIDTH,MediaStore.MediaColumns.HEIGHT,
        MediaStore.MediaColumns.DATE_TAKEN,MediaStore.MediaColumns.DATE_MODIFIED,MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.DURATION};
      try(Cursor cu=c.getContentResolver().query(ContentUris.withAppendedId(base,id),proj,null,null)){
        if(cu!=null&&cu.moveToFirst()){
          o.put("ok",true);
          o.put("name",cu.isNull(0)?"":cu.getString(0)); o.put("size",cu.isNull(1)?0:cu.getLong(1)); o.put("mime",cu.isNull(2)?"":cu.getString(2));
          o.put("w",cu.isNull(3)?0:cu.getInt(3)); o.put("h",cu.isNull(4)?0:cu.getInt(4));
          long taken=cu.isNull(5)?0:cu.getLong(5), mod=cu.isNull(6)?0:cu.getLong(6);
          o.put("ts",taken>0?taken/1000:mod); o.put("path",cu.isNull(7)?"":cu.getString(7)); o.put("dur",cu.isNull(8)?0:cu.getLong(8)/1000);
        } else o.put("ok",false);
      }
    }catch(Exception e){ try{ o.put("ok",false); }catch(Exception x){} }
    return o.toString();
  }

  /** "1:123,3:456" → Uri 목록 */
  static List<Uri> parse(String ids){
    ArrayList<Uri> out=new ArrayList<>();
    if(ids==null) return out;
    for(String p:ids.split(",")){
      String[] kv=p.trim().split(":"); if(kv.length!=2) continue;
      try{ int k=Integer.parseInt(kv[0]); long id=Long.parseLong(kv[1]); if((k==IMG||k==VID)&&id>0) out.add(uri(k,id)); }catch(Exception e){}
    }
    return out;
  }
}
