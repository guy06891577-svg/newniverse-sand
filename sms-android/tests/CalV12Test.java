package kr.newniverse.sms;
import java.util.*;

/**
 * v12: 대표님 시험폰 스크린샷 문장 그대로 — ‘내일 오후5시 치과’, ‘내일 오전 9시 30분 제일치과 예약’.
 * 지금은 2026-11-30(월) 18:39 (Asia/Seoul). 같은 대화의 병원 예약 안내 장문은 그대로 읽혀야 함.
 */
public class CalV12Test{
  static int ok=0,bad=0;
  static void t(String n,boolean c){ if(c) ok++; else { bad++; System.out.println("FAIL "+n);} }
  static long ms(int y,int mo,int d,int h,int mi){ return CalV5Test.ms(y,mo,d,h,mi); }
  static final long NOW=ms(2026,11,30,18,39); // 월요일
  static final String ADDR="01051000093"; // 스크린샷 보낸 곳과 같은 번호
  static final String WHO="내꺼";

  static ApptParser.R parse(String text){ return ApptParser.parse(text,NOW,WHO,ADDR); }

  static void shot(String text,long want,String place,String title){
    ApptParser.R r=parse(text);
    boolean good=r!=null&&r.when==want&&r.hasTime&&"casual".equals(r.src)&&r.ask&&r.trusted
      &&place.equals(r.location)&&title.equals(r.title);
    t("스크린샷 ‘"+text+"’ → "+Casual.label(want,true)+" @"+place+" / "+title,good);
    if(!good) System.out.println("   got "+(r==null?"null · "+ApptParser.stage(text,NOW,WHO,ADDR)
      :Casual.label(r.when,r.hasTime)+" ht="+r.hasTime+" src="+r.src+" @"+r.location+" title="+r.title+" ask="+r.ask));
    if(r!=null){
      String line=Casual.askLine(r);
      t("askLine has date and 넣을까요 for ‘"+text+"’",line.contains(Casual.label(want,true))&&line.contains("달력에 넣을까요?"));
    }
    CalDecide.D d=CalDecide.decide(true,true,text,NOW,WHO,ADDR);
    t("decide ask (never auto) ‘"+text+"’",d.act.equals("ask")&&d.r!=null);
  }

  public static void main(String[] x){
    t("NOW is Monday",ApptParser.cal(NOW).get(Calendar.DAY_OF_WEEK)==Calendar.MONDAY);

    // ---- 대표님 스크린샷 문장 그대로 (붙여 쓴 ‘오후5시’, 공백 있는 ‘오전 9시 30분’) ----
    shot("내일 오후5시 치과", ms(2026,12,1,17,0), "치과", "치과 예약 · 내꺼");
    shot("내일 오전 9시 30분 제일치과 예약", ms(2026,12,1,9,30), "제일치과", "제일치과 예약 · 내꺼");
    // 시험 안내에 쓴 문장
    shot("내일 오후 3시 치과", ms(2026,12,1,15,0), "치과", "치과 예약 · 내꺼");
    shot("내일 오후 5시 치과", ms(2026,12,1,17,0), "치과", "치과 예약 · 내꺼");

    // 날짜·시각만 있어도 dts 는 ‘내일’·붙여 쓴 시각을 읽음
    java.util.List<ApptParser.DT> L=ApptParser.dts("내일 오후5시 치과",NOW);
    t("dts reads 내일+오후5시 as Dec 1 17:00",L.size()==1&&L.get(0).hasTime&&L.get(0).ms==ms(2026,12,1,17,0));

    // 대화 카드: 받은 문자·설정 끄지 않음 → ask 카드. 보낸 문자·끄면 숨김. 아니요·이미 넣음 처리.
    MsgCal.Card c=MsgCal.card("내일 오후5시 치과",NOW,WHO,ADDR,NOW,true,true,false,false);
    t("conv card ask for screenshot line",c!=null&&"ask".equals(c.state)&&c.when==ms(2026,12,1,17,0)&&"치과".equals(c.loc));
    t("conv card hidden when setting off",MsgCal.card("내일 오후5시 치과",NOW,WHO,ADDR,NOW,false,true,false,false)==null);
    t("conv card hidden on outgoing",MsgCal.card("내일 오후5시 치과",NOW,WHO,ADDR,NOW,true,false,false,false)==null);
    t("conv card hidden when dismissed",MsgCal.card("내일 오후5시 치과",NOW,WHO,ADDR,NOW,true,true,true,false)==null);
    c=MsgCal.card("내일 오후5시 치과",NOW,WHO,ADDR,NOW,true,true,false,true);
    t("conv card added state",c!=null&&"added".equals(c.state));
    t("showCards when never asked",MsgCal.showCards(false,false));
    t("showCards when on",MsgCal.showCards(true,true));
    t("v13: cards still shown when auto off",MsgCal.showCards(false,true));

    // 기존 v9 약속 말은 그대로
    ApptParser.R r=ApptParser.parse("내일 2시에 강남역에서 보자",NOW,WHO,ADDR);
    t("v9 cue still works",r!=null&&"casual".equals(r.src)&&r.when==ms(2026,12,1,14,0)&&"강남역".equals(r.location));
    t("still no cue without hosp or 봐 ‘다음주 목요일 2시에 안동대학교’",
      ApptParser.parse("다음주 목요일 2시에 안동대학교",NOW,null,ADDR)==null);
    t("weather still skipped",ApptParser.parse("내일 비 온대",NOW,WHO,ADDR)==null);
    t("‘내일 2시 회의자료 보내줘’ still skipped",ApptParser.parse("내일 2시 회의자료 보내줘",NOW,WHO,ADDR)==null);
    t("hospital word without time skipped",ApptParser.parse("내일 치과",NOW,WHO,ADDR)==null);

    // 같은 번호의 병원 예약 안내 장문(더브레인 형식)은 기존처럼 병원 예약으로 읽힘 — 짧은 문장 수정이 덮어쓰지 않음
    String clinic="[더브레인정신건강의학과]\n장준혁님 예약이 확정되었습니다.\n일시: 2026년 11월 28일(토) 오전 9시 50분 ~ 10시 20분";
    long clinicAt=ms(2026,11,27,15,0);
    ApptParser.R cl=ApptParser.parse(clinic,clinicAt,null,ADDR);
    t("clinic LMS still hosp auto (not casual)",cl!=null&&"hosp".equals(cl.src)&&!cl.ask&&cl.hasTime
      &&cl.when==ms(2026,11,28,9,50)&&cl.title.contains("더브레인정신건강의학과"));
    if(cl==null||!"hosp".equals(cl.src))
      System.out.println("   clinic got "+(cl==null?"null · "+ApptParser.stage(clinic,clinicAt,null,ADDR):cl.src+" "+cl.title+" "+Casual.label(cl.when,cl.hasTime)+" ask="+cl.ask));

    System.out.println("Cal v12 java tests: "+ok+" passed, "+bad+" failed");
    if(bad>0) System.exit(1);
  }
}
