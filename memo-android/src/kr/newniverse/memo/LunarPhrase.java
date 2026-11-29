package kr.newniverse.memo;

import java.util.*;
import java.util.regex.*;

/**
 * 메모 속 음력 날짜(생신·기일·제사 등)를 찾아, 다가오는 양력으로 바꾸고 해마다 넣을 목록을 만들어요.
 * ‘음력’이 날짜 앞이나 뒤에 있어도 되고, 윤달과 음력 12월이 다음 해 양력으로 넘어가는 것도 맞춰요.
 * 제사는 흔히 전날 저녁에 지내서, 달력에는 전날 저녁으로 넣어요. 기일은 그날이에요.
 */
final class LunarPhrase {
  static final Pattern MD=Pattern.compile("(?:(윤)\\s*달\\s*)?(?:(윤)\\s*)?(\\d{1,2})\\s*월\\s*(\\d{1,2})\\s*일");
  static final Pattern LUNAR_WORD=Pattern.compile("음력(?:으로(?:는)?)?");
  static final Pattern YEARLY=Pattern.compile("생신|생일|기일|제삿날|제사날|제사|매년|해마다|매해");
  static final Pattern OCC=Pattern.compile("생신|생일|기일|제삿날|제사날|제사");
  static final Pattern RITE=Pattern.compile("제삿날|제사날|제사");
  static final Pattern JUNK=Pattern.compile("음력(?:으로(?:는)?)?|윤\\s*달|(?:^|\\s)윤(?=\\s*\\d)|알려\\s*줘|알려줘|해\\s*줘|해줘|알람|잊지\\s*말|좀|마다");
  static final Pattern PARTICLE=Pattern.compile("(?:^|\\s)(?:을|를|이|가|은|는|의|에|도|께|께서|으로|로|와|과|한테|에게)(?=\\s|$)");

  static String normalizeKo(String s){
    if(s==null) return "";
    s=s.replace('\n',' ');
    s=replaceKo(s,"(?:(?<![가-힣])|(?<=[력윤]))(십이|십일|시|십|일|이|삼|사|오|유|육|칠|팔|구)\\s*월(?![가-힣]*요일)",
      new String[]{"십이","십일","시","십","일","이","삼","사","오","유","육","칠","팔","구"},
      new int[]{12,11,10,10,1,2,3,4,5,6,6,7,8,9},"월");
    s=replaceKoDay(s);
    return s;
  }
  static String replaceKo(String s,String pat,String[] keys,int[] vals,String unit){
    Matcher m=Pattern.compile(pat).matcher(s); StringBuffer b=new StringBuffer();
    while(m.find()){
      String w=m.group(1); int v=-1;
      for(int i=0;i<keys.length;i++) if(keys[i].equals(w)){ v=vals[i]; break; }
      m.appendReplacement(b, v>0?(v+unit):Matcher.quoteReplacement(m.group()));
    }
    m.appendTail(b); return b.toString();
  }
  static String replaceKoDay(String s){
    Matcher m=Pattern.compile("(?:(?<![가-힣])|(?<=[월력윤\\d]))((?:[이삼])?십[일이삼사오육칠팔구]?|[일이삼사오육칠팔구])\\s*일(?!절|요일|반|부|본|단|상|찍|정|어|자|수|등)").matcher(s);
    StringBuffer b=new StringBuffer();
    while(m.find()){
      Integer v=koDay(m.group(1));
      m.appendReplacement(b, v!=null?(v+"일"):Matcher.quoteReplacement(m.group()));
    }
    m.appendTail(b); return b.toString();
  }
  static Integer koDay(String w){
    if(w==null) return null;
    String[] k={"일","이","삼","사","오","육","칠","팔","구"};
    for(int i=0;i<k.length;i++) if(w.equals(k[i])) return i+1;
    Matcher m=Pattern.compile("^([이삼])?십([일이삼사오육칠팔구])?$").matcher(w);
    if(!m.matches()) return null;
    int tens=m.group(1)==null?1:m.group(1).equals("이")?2:3;
    int one=0; if(m.group(2)!=null) for(int i=0;i<k.length;i++) if(k[i].equals(m.group(2))) one=i+1;
    return tens*10+one;
  }
  static String kin(String n){ return "아부지".equals(n)?"아버지":n; }

  static boolean hasLunarWord(String text){ return text!=null&&LUNAR_WORD.matcher(text).find(); }

  /** 음력 날짜면 Hit, 아니면 null. ‘음력’ 말이 있어야 해요. */
  static ApptPhrase.Hit find(String text,long now){
    if(!hasLunarWord(text)) return null;
    String s=normalizeKo(text);
    Matcher md=MD.matcher(s);
    if(!md.find()) return null;
    boolean leap=(md.group(1)!=null||md.group(2)!=null);
    int lm=Integer.parseInt(md.group(3)), ld=Integer.parseInt(md.group(4));
    if(lm<1||lm>12||ld<1||ld>30) return null;
    Matcher oc=OCC.matcher(s);
    String occasion="";
    while(oc.find()) occasion=oc.group();
    boolean rite=RITE.matcher(occasion).find();
    boolean yearly=YEARLY.matcher(s).find()||!ApptPhrase.EVENT_CUE.matcher(s).find();
    String name=md.replaceFirst(" ");
    name=LUNAR_WORD.matcher(name).replaceAll(" ");
    name=OCC.matcher(name).replaceAll(" ");
    name=JUNK.matcher(name).replaceAll(" ");
    name=PARTICLE.matcher(name).replaceAll(" ");
    name=name.replaceAll("[\\s,·.]+"," ").trim();
    name=kin(name);
    String tag="음 "+(leap?"윤":"")+lm+"."+ld+(rite?", 전날 저녁":"");
    String title;
    if(!name.isEmpty()&&!occasion.isEmpty()) title=name+" "+occasion+" ("+tag+")";
    else if(!occasion.isEmpty()) title=occasion+" ("+tag+")";
    else if(!name.isEmpty()) title=name+" ("+tag+")";
    else title="음력 "+(leap?"윤":"")+lm+"월 "+ld+"일";

    int want=yearly?LunarCal.YEARS:1;
    List<LunarCal.Occ> raw=LunarCal.occurrences(lm,ld,leap,LunarCal.dayStart(now),want+3);
    ArrayList<Long> starts=new ArrayList<>();
    long today=LunarCal.dayStart(now);
    for(LunarCal.Occ o:raw){
      long start=eventStart(o.start,rite);
      if(rite){ if(start<now) continue; }
      else if(LunarCal.dayStart(start)<today) continue;
      starts.add(start);
      if(starts.size()>=want) break;
    }
    if(starts.isEmpty()) return null;

    ApptPhrase.Hit h=new ApptPhrase.Hit();
    h.lunar=true; h.yearly=yearly; h.riteEve=rite; h.lm=lm; h.ld=ld; h.leap=leap;
    h.title=title; h.location=""; h.years=starts.size();
    h.calStarts=new long[starts.size()];
    for(int i=0;i<starts.size();i++) h.calStarts[i]=starts.get(i);
    long first=starts.get(0);
    TimePhrase.Hit t=new TimePhrase.Hit();
    t.when=first; t.explicitTime=rite; t.defaulted=!rite;
    h.when=t; h.allDay=!rite;
    Calendar r=LunarCal.seoul(first);
    if(!rite) r.add(Calendar.DATE,-1);
    r.set(Calendar.HOUR_OF_DAY,9); r.set(Calendar.MINUTE,0); r.set(Calendar.SECOND,0); r.set(Calendar.MILLISECOND,0);
    h.remindAt=r.getTimeInMillis();
    return h;
  }

  static long eventStart(long anniversaryMidnight,boolean rite){
    if(!rite) return anniversaryMidnight;
    Calendar c=LunarCal.seoul(anniversaryMidnight);
    c.add(Calendar.DATE,-1);
    c.set(Calendar.HOUR_OF_DAY,18); c.set(Calendar.MINUTE,0); c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0);
    return c.getTimeInMillis();
  }
}
