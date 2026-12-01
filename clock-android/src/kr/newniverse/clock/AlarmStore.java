package kr.newniverse.clock;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 알람·타이머를 폰 안의 파일에만 저장해요. */
final class AlarmStore {
  final File file, timerFile;
  final Object lock=new Object();
  List<AlarmItem> cache;
  TimerState timer;

  static final class TimerState {
    long id;
    String label="";
    long durationMs;
    long deadline;   // 달리는 중이면 끝나는 시각, 아니면 0
    long remainMs;   // 일시정지 때 남은 시간
    boolean running;
    boolean paused;
    String toJson(){
      return "{\"id\":"+id+",\"label\":"+AlarmItem.jq(label)+",\"durationMs\":"+durationMs
        +",\"deadline\":"+deadline+",\"remainMs\":"+remainMs
        +",\"running\":"+(running?"true":"false")+",\"paused\":"+(paused?"true":"false")+"}";
    }
    static TimerState fromJson(String j){
      if(j==null||j.isEmpty()) return null;
      TimerState t=new TimerState();
      t.id=AlarmItem.jl(j,"id",0);
      t.label=AlarmItem.js(j,"label");
      t.durationMs=AlarmItem.jl(j,"durationMs",0);
      t.deadline=AlarmItem.jl(j,"deadline",0);
      t.remainMs=AlarmItem.jl(j,"remainMs",0);
      t.running=AlarmItem.jb(j,"running",false);
      t.paused=AlarmItem.jb(j,"paused",false);
      return t;
    }
  }

  AlarmStore(Context c){ this(c.getFilesDir()); }
  AlarmStore(File dir){
    file=new File(dir,"alarms.json");
    timerFile=new File(dir,"timer.json");
  }

  List<AlarmItem> all(){
    synchronized(lock){
      if(cache==null) cache=readAll();
      return cache;
    }
  }

  AlarmItem get(long id){
    for(AlarmItem a:all()) if(a.id==id) return a;
    return null;
  }

  void upsert(AlarmItem a){
    synchronized(lock){
      List<AlarmItem> L=new ArrayList<>(all());
      boolean found=false;
      for(int i=0;i<L.size();i++) if(L.get(i).id==a.id){ L.set(i,a); found=true; break; }
      if(!found) L.add(a);
      cache=L; writeAll(L);
    }
  }

  void remove(long id){
    synchronized(lock){
      List<AlarmItem> L=new ArrayList<>();
      for(AlarmItem a:all()) if(a.id!=id) L.add(a);
      cache=L; writeAll(L);
    }
  }

  long nextId(){
    long m=0;
    for(AlarmItem a:all()) if(a.id>m) m=a.id;
    return m+1;
  }

  String listJson(){
    StringBuilder sb=new StringBuilder("[");
    List<AlarmItem> L=all();
    for(int i=0;i<L.size();i++){ if(i>0) sb.append(','); sb.append(L.get(i).toJson()); }
    return sb.append(']').toString();
  }

  TimerState timer(){
    synchronized(lock){
      if(timer==null) timer=readTimer();
      return timer;
    }
  }
  void saveTimer(TimerState t){
    synchronized(lock){
      timer=t;
      writeText(timerFile, t==null?"":t.toJson());
    }
  }
  void clearTimer(){ saveTimer(null); }

  List<AlarmItem> readAll(){
    String s=readText(file);
    List<AlarmItem> out=new ArrayList<>();
    if(s==null||s.isEmpty()) return out;
    int i=0;
    while(i<s.length()){
      int a=s.indexOf('{', i);
      if(a<0) break;
      int depth=0, b=-1;
      for(int k=a;k<s.length();k++){
        char c=s.charAt(k);
        if(c=='{') depth++;
        else if(c=='}'){ depth--; if(depth==0){ b=k; break; } }
        else if(c=='"'){ k++; while(k<s.length()){ if(s.charAt(k)=='\\') k+=2; else if(s.charAt(k)=='"') break; else k++; } }
      }
      if(b<0) break;
      AlarmItem it=AlarmItem.fromJson(s.substring(a,b+1));
      if(it!=null && it.id>0) out.add(it);
      i=b+1;
    }
    return out;
  }
  TimerState readTimer(){
    String s=readText(timerFile);
    if(s==null||s.isEmpty()) return null;
    return TimerState.fromJson(s);
  }
  void writeAll(List<AlarmItem> L){
    StringBuilder sb=new StringBuilder("[");
    for(int i=0;i<L.size();i++){ if(i>0) sb.append(','); sb.append(L.get(i).toJson()); }
    writeText(file, sb.append(']').toString());
  }
  static String readText(File f){
    if(f==null||!f.isFile()) return "";
    try(FileInputStream in=new FileInputStream(f)){
      byte[] b=new byte[(int)Math.min(f.length(), 1_000_000)];
      int n=in.read(b);
      return n<=0?"":new String(b,0,n,StandardCharsets.UTF_8);
    }catch(Exception e){ return ""; }
  }
  static void writeText(File f, String s){
    try(FileOutputStream out=new FileOutputStream(f)){
      out.write((s==null?"":s).getBytes(StandardCharsets.UTF_8));
    }catch(Exception e){}
  }
}
