package kr.newniverse.phone;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** v7 화면 보내기: 편집한 PNG를 공유 시트(카카오톡 등)에 잠깐 내줌. 앱 밖에서는 열 수 없고, 읽을 때만 허락 */
public class SharePhotoProvider extends ContentProvider {
  static final String AUTH="kr.newniverse.phone.sharephoto";
  static final String NAME="screen.png";
  static final Uri URI=Uri.parse("content://"+AUTH+"/"+NAME);

  static File dir(Context c){ File d=new File(c.getCacheDir(),"share"); d.mkdirs(); return d; }
  static File file(Context c){ return new File(dir(c),NAME); }
  static void wipeOld(Context c){
    try{
      File[] fs=dir(c).listFiles(); if(fs==null) return;
      long now=System.currentTimeMillis();
      for(File f:fs) if(now-f.lastModified()>24*60*60*1000L) f.delete();
    }catch(Exception e){}
  }

  @Override public boolean onCreate(){ return true; }
  @Override public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
    if(!NAME.equals(u.getLastPathSegment())) throw new FileNotFoundException();
    // 밖에서는 읽기만 (쓰기는 앱이 파일로 직접)
    if(mode!=null&&mode.contains("w")) throw new FileNotFoundException();
    File f=file(getContext());
    if(!f.exists()) throw new FileNotFoundException();
    return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
  }
  @Override public String getType(Uri u){ return ShareLogic.MIME; }
  @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){
    File f=file(getContext());
    MatrixCursor c=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
    c.addRow(new Object[]{ShareLogic.DISPLAY,f.exists()?f.length():0L}); return c;
  }
  @Override public Uri insert(Uri u,ContentValues v){ return null; }
  @Override public int delete(Uri u,String s,String[] a){ return file(getContext()).delete()?1:0; }
  @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
}
