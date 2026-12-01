package kr.newniverse.clock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * 한국 국경일·공휴일 표(kasi_holidays_official.json).
 * 표에 있는 날짜만 공휴일로 보고, 표 밖 해는 공휴일이 아니라고 본다(지어내지 않음).
 */
final class Holidays {
  /** yyyymmdd → 이름(같은 날이 여러 이름이면 · 로 이음) */
  final Map<Integer,String> byDay=new HashMap<>();
  int minY=0, maxY=0;

  static Holidays load(InputStream in) throws Exception {
    StringBuilder sb=new StringBuilder();
    try(BufferedReader br=new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))){
      char[] buf=new char[4096]; int n;
      while((n=br.read(buf))>0) sb.append(buf,0,n);
    }
    return parse(sb.toString());
  }
  static Holidays loadFile(File f) throws Exception {
    try(InputStream in=new FileInputStream(f)){ return load(in); }
  }

  static Holidays parse(String json){
    Holidays h=new Holidays();
    if(json==null) return h;
    // "2026": [ [ "이름", "2026-01-01", "2026-01-01", "h" ], ... ]
    int i=0, n=json.length();
    while(i<n){
      int yq=json.indexOf('"', i);
      if(yq<0) break;
      int yq2=json.indexOf('"', yq+1);
      if(yq2<0) break;
      String key=json.substring(yq+1,yq2);
      i=yq2+1;
      if(key.length()!=4 || key.charAt(0)<'1' || key.charAt(0)>'9') continue;
      int year;
      try{ year=Integer.parseInt(key); }catch(NumberFormatException e){ continue; }
      int colon=json.indexOf(':', i);
      if(colon<0) break;
      int arr=json.indexOf('[', colon);
      if(arr<0) break;
      int end=matchArr(json, arr);
      if(end<0) break;
      parseYearArr(h, json.substring(arr, end+1), year);
      i=end+1;
    }
    return h;
  }

  static int matchArr(String s, int open){
    int depth=0;
    for(int i=open;i<s.length();i++){
      char c=s.charAt(i);
      if(c=='[') depth++;
      else if(c==']'){ depth--; if(depth==0) return i; }
      else if(c=='"'){
        i++;
        while(i<s.length()){
          char d=s.charAt(i);
          if(d=='\\') i+=2;
          else if(d=='"') break;
          else i++;
        }
      }
    }
    return -1;
  }

  static void parseYearArr(Holidays h, String arr, int year){
    // entries are ["name","start","end","kind"]
    int i=0;
    while(true){
      int a=arr.indexOf('[', i+1);
      if(a<0) break;
      int b=arr.indexOf(']', a);
      if(b<0) break;
      List<String> fields=new ArrayList<>();
      int p=a+1;
      while(p<b){
        int q=arr.indexOf('"', p);
        if(q<0||q>b) break;
        int q2=arr.indexOf('"', q+1);
        if(q2<0||q2>b) break;
        fields.add(arr.substring(q+1,q2));
        p=q2+1;
      }
      if(fields.size()>=3){
        String name=fields.get(0);
        int aDay=ymd(fields.get(1));
        int bDay=ymd(fields.get(2));
        if(aDay>0 && bDay>0){
          if(bDay<aDay){ int t=aDay; aDay=bDay; bDay=t; }
          for(int d=aDay; d<=bDay; d=nextDay(d)){
            String prev=h.byDay.get(d);
            h.byDay.put(d, prev==null||prev.equals(name)?name:prev+" · "+name);
          }
          if(h.minY==0||year<h.minY) h.minY=year;
          if(year>h.maxY) h.maxY=year;
        }
      }
      i=b;
    }
  }

  static int ymd(String iso){
    if(iso==null || iso.length()<10) return 0;
    try{
      int y=Integer.parseInt(iso.substring(0,4));
      int m=Integer.parseInt(iso.substring(5,7));
      int d=Integer.parseInt(iso.substring(8,10));
      if(m<1||m>12||d<1||d>31) return 0;
      return y*10000+m*100+d;
    }catch(NumberFormatException e){ return 0; }
  }

  static int nextDay(int ymd){
    int y=ymd/10000, m=(ymd/100)%100, d=ymd%100;
    Calendar c=Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    c.clear();
    c.set(y, m-1, d);
    c.add(Calendar.DATE, 1);
    return c.get(Calendar.YEAR)*10000+(c.get(Calendar.MONTH)+1)*100+c.get(Calendar.DAY_OF_MONTH);
  }

  static int key(int y,int m,int d){ return y*10000+m*100+d; }

  boolean knownYear(int y){ return minY>0 && y>=minY && y<=maxY; }
  boolean isHoliday(int y,int m,int d){ return byDay.containsKey(key(y,m,d)); }
  boolean isHoliday(int ymd){ return byDay.containsKey(ymd); }
  String name(int y,int m,int d){ return byDay.get(key(y,m,d)); }
  String name(int ymd){ return byDay.get(ymd); }
  int size(){ return byDay.size(); }
  Map<Integer,String> all(){ return Collections.unmodifiableMap(byDay); }
}
