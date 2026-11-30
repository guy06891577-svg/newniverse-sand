package kr.newniverse.sms;
import java.util.*;

/**
 * v13: 확실한 예약 문자만 자동으로 달력에 넣고, 친구·광고는 넣지 않음.
 * 넣은 뒤 취소하면 지워짐. 같은 문자 id·같은 시각/제목은 두 번 넣지 않음.
 * 지금은 2026-11-30(월) 18:39 (Asia/Seoul).
 */
public class CalV13Test{
  static int ok=0,bad=0;
  static void t(String n,boolean c){ if(c) ok++; else { bad++; System.out.println("FAIL "+n);} }
  static long ms(int y,int mo,int d,int h,int mi){ return CalV5Test.ms(y,mo,d,h,mi); }
  static final long NOW=ms(2026,11,30,18,39);
  static final String CLINIC="[더브레인정신건강의학과]\n장준혁님 예약이 확정되었습니다.\n일시: 2026년 12월 3일(목) 오전 9시 50분 ~ 10시 20분";
  static final String CLINIC_ADDR="0548401114";
  static final String FRIEND="01051000093";

  static class Fake implements CalLogic.Store{
    List<CalLogic.Entry> l=new ArrayList<>(); Map<Long,CalLogic.Entry> cal=new LinkedHashMap<>(); long seq=100; int ins=0,upd=0,del=0;
    public List<CalLogic.Entry> load(){ List<CalLogic.Entry> r=new ArrayList<>(); for(CalLogic.Entry e:l) r.add(e.copy()); return r; }
    public void save(List<CalLogic.Entry> x){ l=new ArrayList<>(); for(CalLogic.Entry e:x) l.add(e.copy()); }
    public long insert(CalLogic.Entry e){ ins++; long id=++seq; cal.put(id,e.copy()); return id; }
    public void update(CalLogic.Entry e){ upd++; CalLogic.Entry x=cal.get(e.id); if(x!=null){ x.start=e.start; x.allDay=e.allDay; } }
    public void delete(CalLogic.Entry e){ del++; cal.remove(e.id); }
  }

  public static void main(String[] args){
    t("NOW is Monday",ApptParser.cal(NOW).get(Calendar.DAY_OF_WEEK)==Calendar.MONDAY);

    // ---- 1. 확정 문자는 자동 ----
    ApptParser.R cl=ApptParser.parse(CLINIC,NOW,null,CLINIC_ADDR);
    t("clinic 예약이 확정 + 일시 → hosp, time, not ask",
      cl!=null&&"hosp".equals(cl.src)&&!cl.ask&&cl.trusted&&cl.hasTime&&cl.when==ms(2026,12,3,9,50)&&cl.title.contains("더브레인정신건강의학과"));
    if(cl==null||cl.ask)
      System.out.println("   clinic got "+(cl==null?"null · "+ApptParser.stage(CLINIC,NOW,null,CLINIC_ADDR):cl.src+" ask="+cl.ask+" "+cl.title+" "+Casual.label(cl.when,cl.hasTime)));
    CalDecide.D d=CalDecide.decide(true,true,CLINIC,NOW,null,CLINIC_ADDR);
    t("clinic decide auto",d.act.equals("auto")&&d.r!=null&&!d.r.ask);

    String done="[서울치과의원] 홍길동님 예약되었습니다. 2026.12.05(토) 14:30";
    d=CalDecide.decide(true,true,done,NOW,null,"02-123-4567");
    t("예약되었습니다 + 02 대표번호 → auto",d.act.equals("auto")&&d.r!=null&&d.r.hasTime&&d.r.when==ms(2026,12,5,14,30));

    String guide="[예약안내] 12월 8일 오전 10시 예약 안내드립니다. 문의 1588-1234";
    d=CalDecide.decide(true,true,guide,NOW,null,"1588-1234");
    t("예약 안내 + 1588 + 날짜·시각 → auto (머리말에 병원 이름 없어도)",d.act.equals("auto")&&d.r!=null&&d.r.trusted&&d.r.hasTime&&d.r.when==ms(2026,12,8,10,0));
    t("1588 is biz, not a mobile",ApptParser.isBizNumber("1588-1234")&&!ApptParser.isBizNumber("01051000093")&&ApptParser.isBizNumber("02-123-4567")&&ApptParser.isBizNumber("+82548401114"));

    // 날짜만 있고 시각이 없으면 자동이 아님(카드)
    String dateOnly="[안동병원] 장준혁님 12월 10일 예약이 확정되었습니다.";
    d=CalDecide.decide(true,true,dateOnly,NOW,null,CLINIC_ADDR);
    t("date but no time → ask",d.act.equals("ask")&&d.r!=null&&!d.r.hasTime);

    // ---- 2. 친구 문자는 카드 ----
    String q="내일 치과 갈까?";
    ApptParser.R fr=ApptParser.parse(q,NOW,"내꺼",FRIEND);
    t("‘내일 치과 갈까?’ is casual ask card",
      fr!=null&&"casual".equals(fr.src)&&fr.ask&&fr.trusted&&!fr.hasTime&&"치과".equals(fr.location)&&fr.when==ms(2026,12,1,0,0));
    if(fr==null)
      System.out.println("   갈까 got null · "+ApptParser.stage(q,NOW,"내꺼",FRIEND)+" · "+Casual.whyNot(q,NOW));
    d=CalDecide.decide(true,true,q,NOW,"내꺼",FRIEND);
    t("decide ask for 갈까 (never auto)",d.act.equals("ask")&&d.r!=null&&d.r.ask);
    MsgCal.Card c=MsgCal.card(q,NOW,"내꺼",FRIEND,NOW,true,true,false,false);
    t("conv card ask for 갈까",c!=null&&"ask".equals(c.state)&&"치과".equals(c.loc));

    String shortHosp="내일 오후5시 치과";
    d=CalDecide.decide(true,true,shortHosp,NOW,"내꺼",FRIEND);
    t("‘내일 오후5시 치과’ still ask, never auto",d.act.equals("ask")&&d.r!=null&&d.r.ask&&d.r.hasTime);
    t("‘내일 치과’ without 갈까 still skipped",ApptParser.parse("내일 치과",NOW,"내꺼",FRIEND)==null);

    String friendConfirm="12/3 오후 3시 예약 확인했어. 그때 보자";
    d=CalDecide.decide(true,true,friendConfirm,NOW,"김철수","010-1234-5678");
    t("친구 ‘예약 확인했어’는 카드",d.act.equals("ask")&&d.r!=null&&d.r.ask);

    // ---- 3. 광고 제외 ----
    String ad="(광고)[안동치과] 12/3 14:30 예약 확정 시 임플란트 할인 무료수신거부 080-123-4567";
    d=CalDecide.decide(true,true,ad,NOW,null,"1588-0000");
    t("ad skipped", "ad".equals(d.reason)&&!"auto".equals(d.act)&&d.r==null);
    t("ad card hidden",MsgCal.card(ad,NOW,null,"1588-0000",NOW,true,true,false,false)==null);
    t("isAd",SmsSafety.isAd(ad)&&SmsSafety.isAd("[광고] 예약 확정 12/5 14:00"));

    // ---- 4. 권한 없음·설정 끔 → 카드로 대체 (자동 아님) ----
    d=CalDecide.decide(true,false,CLINIC,NOW,null,CLINIC_ADDR);
    t("no calendar perm → ask, not auto",d.act.equals("ask")&&"noperm".equals(d.reason)&&d.r!=null);
    d=CalDecide.decide(false,true,CLINIC,NOW,null,CLINIC_ADDR);
    t("auto setting off → ask, not skip",d.act.equals("ask")&&"off".equals(d.reason)&&d.r!=null);

    // ---- 5. 같은 문자 id · 같은 시각/제목 중복 금지 ----
    Set<String> seen=new LinkedHashSet<>();
    d=CalDecide.decide(true,true,CLINIC,NOW,null,CLINIC_ADDR);
    t("first time auto",d.act.equals("auto"));
    d=CalDecide.afterSeen(d,"s1001",seen);
    t("unseen id still auto",d.act.equals("auto"));
    CalIds.mark(seen,"s1001");
    d=CalDecide.afterSeen(CalDecide.decide(true,true,CLINIC,NOW,null,CLINIC_ADDR),"s1001",seen);
    t("same message id → skip dup",d.act.equals("skip")&&"dup".equals(d.reason)&&d.r!=null);
    d=CalDecide.afterSeen(CalDecide.decide(true,true,CLINIC,NOW,null,CLINIC_ADDR),"s1002",seen);
    t("different message id not blocked by id set",d.act.equals("auto"));

    Fake f=new Fake();
    CalLogic.Out o=CalLogic.apply(f,cl,CLINIC_ADDR,false);
    t("insert clinic",o.op.equals("add")&&f.ins==1&&o.e.title.contains("더브레인정신건강의학과"));
    o=CalLogic.apply(f,cl,CLINIC_ADDR,false);
    t("same time+title not inserted again",o.op.equals("dup")&&f.ins==1);
    t("MsgCal.already sees it",MsgCal.already(f.load(),cl,CLINIC_ADDR));
    t("CalIds.sameEvent",CalIds.sameEvent(f.load(),cl));

    // ---- 6. 취소하면 일정 삭제, 자동으로 다시 안 들어감 ----
    CalLogic.Entry added=o.e!=null?o.e.copy():f.l.get(0).copy();
    // re-get the added one from first insert
    added=f.l.get(0).copy();
    CalLogic.undo(f,"add",added,null);
    t("undo add deletes calendar event",f.cal.isEmpty()&&f.del>=1);
    t("list marks undone so auto will not re-add",f.l.stream().anyMatch(e->e.undone));
    o=CalLogic.apply(f,cl,CLINIC_ADDR,false);
    t("auto after cancel does not re-insert",o.op.equals("dup")&&f.ins==1);
    o=CalLogic.apply(f,cl,CLINIC_ADDR,true);
    t("manual 넣기 after cancel can re-insert",o.op.equals("add")&&f.ins==2);

    // 카드 상태: 넣은 뒤 added, 아니요면 숨김
    c=MsgCal.card(CLINIC,NOW,null,CLINIC_ADDR,NOW,true,true,false,true);
    t("added card state after auto",c!=null&&"added".equals(c.state));
    t("added line has date",MsgCal.addedLine(cl).contains("12월 3일")&&MsgCal.addedLine(cl).contains("오전 9시"));
    t("dismissed hides card",MsgCal.card(CLINIC,NOW,null,CLINIC_ADDR,NOW,true,true,true,false)==null);
    t("showCards even when auto off",MsgCal.showCards(false,true));

    // 기존 v12 짧은 병원 약속·입금 안전: 이 파서가 병원 장문을 덮어쓰지 않음은 위에서 clinic src=hosp 로 확인
    t("v9 cue still works",ApptParser.parse("내일 2시에 강남역에서 보자",NOW,"내꺼",FRIEND)!=null);

    System.out.println("Cal v13 java tests: "+ok+" passed, "+bad+" failed");
    if(bad>0) System.exit(1);
  }
}
