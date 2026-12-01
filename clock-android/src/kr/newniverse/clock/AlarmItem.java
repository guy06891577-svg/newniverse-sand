package kr.newniverse.clock;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** 알람 한 개. days 는 Calendar.SUNDAY(1)…SATURDAY(7). 비어 있으면 한 번만. */
final class AlarmItem {
  long id;
  int hour, minute;
  String label="";
  boolean on=true;
  /** Calendar 요일 상수, 오름차순, 중복 없음. 빈 목록 = 한 번만. */
  final List<Integer> days=new ArrayList<>();
  boolean skipHoliday;
  int snoozeMin=10;
  long snoozeUntil;
  boolean vibrate=true;
  /** 한 번 알람이 울린 뒤 끈 시각(0이면 아직). 반복 알람은 쓰지 않음. */
  boolean firedOnce;

  AlarmItem copy(){
    AlarmItem n=new AlarmItem();
    n.id=id; n.hour=hour; n.minute=minute; n.label=label; n.on=on;
    n.days.addAll(days); n.skipHoliday=skipHoliday; n.snoozeMin=snoozeMin;
    n.snoozeUntil=snoozeUntil; n.vibrate=vibrate; n.firedOnce=firedOnce;
    return n;
  }

  boolean repeats(){ return !days.isEmpty(); }

  String daysLabel(){
    if(days.isEmpty()) return "한 번만";
    if(days.size()==7) return "매일";
    boolean weekday=days.size()==5;
    if(weekday){
      weekday=true;
      for(int d=Calendar.MONDAY; d<=Calendar.FRIDAY; d++) if(!days.contains(d)) weekday=false;
      if(weekday) return "평일";
    }
    if(days.size()==2 && days.contains(Calendar.SATURDAY)&&days.contains(Calendar.SUNDAY)) return "주말";
    String[] ko={"","일","월","화","수","목","금","토"};
    StringBuilder sb=new StringBuilder();
    for(int d:days){ if(sb.length()>0) sb.append(' '); sb.append(ko[d]); }
    return sb.toString();
  }

  String timeLabel(){ return String.format(Locale.US, "%02d:%02d", hour, minute); }

  String toJson(){
    StringBuilder sb=new StringBuilder();
    sb.append('{');
    sb.append("\"id\":").append(id);
    sb.append(",\"hour\":").append(hour);
    sb.append(",\"minute\":").append(minute);
    sb.append(",\"label\":").append(jq(label));
    sb.append(",\"on\":").append(on?"true":"false");
    sb.append(",\"days\":[");
    for(int i=0;i<days.size();i++){ if(i>0) sb.append(','); sb.append(days.get(i)); }
    sb.append(']');
    sb.append(",\"skipHoliday\":").append(skipHoliday?"true":"false");
    sb.append(",\"snoozeMin\":").append(snoozeMin);
    sb.append(",\"snoozeUntil\":").append(snoozeUntil);
    sb.append(",\"vibrate\":").append(vibrate?"true":"false");
    sb.append(",\"firedOnce\":").append(firedOnce?"true":"false");
    sb.append('}');
    return sb.toString();
  }

  static String jq(String s){
    if(s==null) return "\"\"";
    StringBuilder sb=new StringBuilder("\"");
    for(int i=0;i<s.length();i++){
      char c=s.charAt(i);
      if(c=='\\' || c=='"') sb.append('\\').append(c);
      else if(c=='\n') sb.append("\\n");
      else if(c=='\r') sb.append("\\r");
      else if(c<' ') sb.append(' ');
      else sb.append(c);
    }
    return sb.append('"').toString();
  }

  static AlarmItem fromJson(String json){
    if(json==null) return null;
    AlarmItem a=new AlarmItem();
    a.id=jl(json,"id",0);
    a.hour=clamp((int)jl(json,"hour",7),0,23);
    a.minute=clamp((int)jl(json,"minute",0),0,59);
    a.label=js(json,"label");
    if(a.label.length()>40) a.label=a.label.substring(0,40);
    a.on=jb(json,"on",true);
    a.skipHoliday=jb(json,"skipHoliday",false);
    a.snoozeMin=clamp((int)jl(json,"snoozeMin",10),1,60);
    a.snoozeUntil=jl(json,"snoozeUntil",0);
    a.vibrate=jb(json,"vibrate",true);
    a.firedOnce=jb(json,"firedOnce",false);
    a.days.clear();
    String arr=jarr(json,"days");
    if(arr!=null){
      for(String p:arr.split(",")){
        p=p.trim(); if(p.isEmpty()) continue;
        try{
          int d=Integer.parseInt(p);
          if(d>=Calendar.SUNDAY && d<=Calendar.SATURDAY && !a.days.contains(d)) a.days.add(d);
        }catch(NumberFormatException e){}
      }
      a.days.sort(Integer::compareTo);
    }
    return a;
  }

  static int clamp(int v,int lo,int hi){ return v<lo?lo:v>hi?hi:v; }

  static long jl(String j,String k,long def){
    String v=raw(j,k); if(v==null) return def;
    try{ return Long.parseLong(v.trim()); }catch(NumberFormatException e){ return def; }
  }
  static boolean jb(String j,String k,boolean def){
    String v=raw(j,k); if(v==null) return def;
    v=v.trim();
    if("true".equals(v)) return true;
    if("false".equals(v)) return false;
    return def;
  }
  static String js(String j,String k){
    int p=idx(j,k); if(p<0) return "";
    int c=j.indexOf(':', p);
    if(c<0) return "";
    int q=skipSp(j,c+1);
    if(q>=j.length()||j.charAt(q)!='"') return "";
    StringBuilder sb=new StringBuilder();
    for(int i=q+1;i<j.length();i++){
      char ch=j.charAt(i);
      if(ch=='\\'){ if(i+1<j.length()){ char n=j.charAt(++i); sb.append(n=='n'?'\n':n); } }
      else if(ch=='"') break;
      else sb.append(ch);
    }
    return sb.toString();
  }
  static String jarr(String j,String k){
    int p=idx(j,k); if(p<0) return null;
    int c=j.indexOf(':', p);
    if(c<0) return null;
    int a=j.indexOf('[', c);
    int b=j.indexOf(']', a);
    if(a<0||b<0) return null;
    return j.substring(a+1,b);
  }
  static int idx(String j,String k){
    String needle="\""+k+"\"";
    int p=0;
    while(true){
      int i=j.indexOf(needle,p);
      if(i<0) return -1;
      int after=i+needle.length();
      int c=skipSp(j,after);
      if(c<j.length() && j.charAt(c)==':') return i;
      p=after;
    }
  }
  static int skipSp(String j,int i){
    while(i<j.length()){ char c=j.charAt(i); if(c!=' '&&c!='\n'&&c!='\r'&&c!='\t') break; i++; }
    return i;
  }
  static String raw(String j,String k){
    int p=idx(j,k); if(p<0) return null;
    int c=j.indexOf(':', p);
    if(c<0) return null;
    int i=skipSp(j,c+1);
    if(i>=j.length()) return null;
    if(j.charAt(i)=='"'||j.charAt(i)=='['||j.charAt(i)=='{') return null;
    int e=i;
    while(e<j.length()){ char ch=j.charAt(e); if(ch==','||ch=='}'||ch==']'||ch==' '||ch=='\n') break; e++; }
    return j.substring(i,e);
  }
}
