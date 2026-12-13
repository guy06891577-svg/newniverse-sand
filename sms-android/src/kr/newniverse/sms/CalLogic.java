package kr.newniverse.sms;

import java.util.*;

/** v2: 달력에 넣기·고치기·빼기 규칙(순수 자바). 실제 달력 쓰기는 Store 가 함 (CalStore). */
final class CalLogic {
  static final class Entry { long id; String sender="", org="", title="", location=""; long start, end; boolean allDay, undone;
    Entry copy(){ Entry e=new Entry(); e.id=id; e.sender=sender; e.org=org; e.title=title; e.location=location; e.start=start; e.end=end; e.allDay=allDay; e.undone=undone; return e; } }
  interface Store { List<Entry> load(); void save(List<Entry> l); long insert(Entry e); void update(Entry e); void delete(Entry e); }
  static final class Out { String op="none"; Entry e, prev; }

  /** v16: 달력에 쓸 끝 시각 — 읽은 끝(end)이 시작보다 늦으면 그대로, 아니면 장소가 있으면 60분·없으면 30분 (새로 넣을 때와 고칠 때 똑같이) */
  static long endOf(Entry e){ return e.end>e.start?e.end:e.start+defaultLen(e); }
  static long defaultLen(Entry e){ return (e.location!=null&&!e.location.isEmpty()?60L:30L)*60*1000; }

  static String dg(String s){ return s==null?"":s.replaceAll("[^0-9+]",""); }
  static Entry find(List<Entry> l,String sender,String org,long day){
    for(Entry e:l) if(!e.undone&&e.id>0&&e.org.equals(org)&&dg(e.sender).equals(dg(sender))&&ApptParser.dayOf(e.start)==day) return e; return null; }

  static Out apply(Store s,ApptParser.R r,String sender,boolean manual){
    Out o=new Out(); List<Entry> l=s.load();
    if(r.kind==ApptParser.CANCEL){ Entry m=find(l,sender,r.org,ApptParser.dayOf(r.when)); if(m==null) return o;
      o.prev=m.copy(); s.delete(m); l.remove(m); s.save(l); o.op="delete"; return o; }
    if(r.kind==ApptParser.CHANGE&&r.oldWhen!=0){ Entry m=find(l,sender,r.org,ApptParser.dayOf(r.oldWhen));
      if(m!=null){ o.prev=m.copy();
        // v16: 끝나는 시간 — 변경 문자에 끝 시각이 있으면 그것, 없으면 원래 길이(원래 끝 − 원래 시작)를 새 시작에 더함
        long oldLen=(!m.allDay&&endOf(m)>m.start)?endOf(m)-m.start:0;
        m.start=r.when; m.allDay=!r.hasTime;
        if(m.allDay) m.end=0;
        else if(r.endMs>r.when) m.end=r.endMs;
        else m.end=m.start+(oldLen>0?oldLen:defaultLen(m));
        s.update(m); s.save(l); o.e=m; o.op="update"; return o; } }
    long start=r.when; boolean all=!r.hasTime||r.kind==ApptParser.PARCEL;
    for(Entry e:l) if(e.org.equals(r.org)&&e.start==start&&e.allDay==all){
      if(e.undone&&manual){ l.remove(e); break; }
      o.op="dup"; o.e=e; return o; }
    Entry n=new Entry(); n.sender=sender==null?"":sender; n.org=r.org; n.title=r.title; n.location=r.location==null?"":r.location; n.start=start; n.end=r.endMs; n.allDay=all;
    n.id=s.insert(n); if(n.id<=0){ o.op="fail"; return o; }
    l.add(n); while(l.size()>300) l.remove(0); s.save(l); o.e=n; o.op="add"; return o;
  }
  /** 알림의 '취소' */
  static void undo(Store s,String op,Entry e,Entry prev){
    List<Entry> l=s.load();
    if("add".equals(op)&&e!=null){ Entry m=null; for(Entry x:l) if(x.id==e.id) m=x; if(m!=null){ s.delete(m); m.undone=true; m.id=-System.nanoTime()%1000000-1; } else { Entry t=e.copy(); s.delete(e); t.undone=true; t.id=-1; l.add(t); } s.save(l); }
    else if("update".equals(op)&&e!=null&&prev!=null){ for(Entry x:l) if(x.id==e.id){ x.start=prev.start; x.allDay=prev.allDay; x.end=prev.end; s.update(x); } s.save(l); }
    else if("delete".equals(op)&&prev!=null){ Entry n=prev.copy(); n.id=s.insert(n); if(n.id>0){ l.add(n); s.save(l); } }
  }
}
