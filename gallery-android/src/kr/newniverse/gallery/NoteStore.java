package kr.newniverse.gallery;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 즐겨찾기·한 줄 메모·문서 표시를 앱 안 파일 하나(notes.tsv)에 저장해요. 인터넷·클라우드 없음.
 * 줄 형식: id \t 즐겨찾기(0/1) \t 문서표시(-1 자동·0 빼기·1 넣기) \t 메모(\\t \\n \\\\ 이스케이프)
 */
final class NoteStore {
  static final int MEMO_MAX=80;
  static final class Note { boolean fav; int doc=-1; String memo=""; boolean empty(){ return !fav&&doc<0&&(memo==null||memo.isEmpty()); } }
  final File file;
  final Map<Long,Note> map=new LinkedHashMap<>();
  NoteStore(File file){ this.file=file; load(); }

  synchronized void load(){
    map.clear();
    if(!file.exists()) return;
    try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){
      String line;
      while((line=r.readLine())!=null){
        String[] f=line.split("\t",-1); if(f.length<4) continue;
        try{ Note n=new Note(); n.fav="1".equals(f[1]); n.doc=Integer.parseInt(f[2]); n.memo=unesc(f[3]); map.put(Long.parseLong(f[0]),n); }catch(Exception e){}
      }
    }catch(IOException e){}
  }
  synchronized boolean save(){
    File tmp=new File(file.getPath()+".tmp");
    try(Writer w=new OutputStreamWriter(new FileOutputStream(tmp),StandardCharsets.UTF_8)){
      for(Map.Entry<Long,Note> e:map.entrySet()){ Note n=e.getValue(); if(n.empty()) continue;
        w.write(e.getKey()+"\t"+(n.fav?"1":"0")+"\t"+n.doc+"\t"+esc(n.memo)+"\n"); }
    }catch(IOException e){ tmp.delete(); return false; }
    return tmp.renameTo(file);   // 다 쓴 뒤 바꿔치기: 쓰다 끊겨도 예전 파일이 남아요
  }
  synchronized Note get(long id){ Note n=map.get(id); if(n==null){ n=new Note(); map.put(id,n); } return n; }
  synchronized boolean setFav(long id,boolean on){ get(id).fav=on; cleanup(id); return save(); }
  synchronized boolean setDoc(long id,int v){ get(id).doc=v<0?-1:(v>0?1:0); cleanup(id); return save(); }
  synchronized boolean setMemo(long id,String m){ get(id).memo=clean(m); cleanup(id); return save(); }
  private void cleanup(long id){ Note n=map.get(id); if(n!=null&&n.empty()) map.remove(id); }

  /** 한 줄로: 줄바꿈·탭은 빈칸으로, 앞뒤 빈칸 없앰, 80자까지 */
  static String clean(String m){
    if(m==null) return "";
    String s=m.replace('\r',' ').replace('\n',' ').replace('\t',' ').trim().replaceAll(" {2,}"," ");
    if(s.codePointCount(0,s.length())>MEMO_MAX) s=s.substring(0,s.offsetByCodePoints(0,MEMO_MAX));
    return s;
  }
  static String esc(String s){ if(s==null) return ""; return s.replace("\\","\\\\").replace("\t","\\t").replace("\n","\\n"); }
  static String unesc(String s){
    StringBuilder b=new StringBuilder();
    for(int i=0;i<s.length();i++){ char c=s.charAt(i); if(c=='\\'&&i+1<s.length()){ char d=s.charAt(++i); b.append(d=='t'?'\t':d=='n'?'\n':d); } else b.append(c); }
    return b.toString();
  }
}
