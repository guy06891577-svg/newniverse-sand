package kr.newniverse.sms;
import java.util.*;
/** v17: 연도 읽기(내년·다음 해·올해·2027년·27년·'27년·27.1.6·작년)와 새 일정 말. 받은 때 2026-12-16(수) 10:00 */
public class CalV17Test{
  static int ok=0,bad=0;
  static void t(String n,boolean c){ if(c) ok++; else { bad++; System.out.println("FAIL "+n);} }
  static long ms(int y,int mo,int d,int h,int mi){ Calendar c=Calendar.getInstance(ApptParser.TZ); c.clear(); c.set(y,mo-1,d,h,mi,0); return c.getTimeInMillis(); }
  static final long AT=ms(2026,12,16,10,0);
  static final String WHO="친구", ADDR="01012345678";
  static ApptParser.R p(String s){ return ApptParser.parse(s,AT,WHO,ADDR); }
  static void at(String s,long want){ ApptParser.R r=p(s); t("‘"+s+"’ → 일정",r!=null); if(r!=null) t("‘"+s+"’ 때 "+want+" 인데 "+r.when,r.when==want); }
  static void none(String s){ t("‘"+s+"’ → 일정 아님",p(s)==null); }

  public static void main(String[] a){
    TimeZone.setDefault(ApptParser.TZ);
    at("내년 12월 20일 오후 2시 회의",ms(2027,12,20,14,0));
    at("27년 12월 20일 오후 2시 회의",ms(2027,12,20,14,0));
    none("작년 1월 6일 회의");
    t("작년은 지난 때로 진단",ApptParser.stage("작년 1월 6일 회의",AT,WHO,ADDR).equals("parse:past"));
    none("작년 12월 20일 오후 2시에 봐");
    at("27.1.6 교육",ms(2027,1,6,0,0));
    at("'27년 1월 6일 오후 2시 수업",ms(2027,1,6,14,0));
    at("2027년 1월 6일 오후 2시 약속",ms(2027,1,6,14,0));
    at("다음 해 3월 2일 강의",ms(2027,3,2,0,0));
    at("올해 12월 30일 오후 2시 출장",ms(2026,12,30,14,0));
    at("내년 12월 20일 오후 2시에 안동대학교서 봐",ms(2027,12,20,14,0));
    at("1월 6일 오후 2시 행사",ms(2027,1,6,14,0));
    at("12월 20일 오후 3시 연수",ms(2026,12,20,15,0));
    // 카드에 연도
    ApptParser.R r=p("내년 12월 20일 오후 2시 회의");
    t("카드 연도",r!=null&&Casual.askLine(r).startsWith("2027년 12월 20일(월) 오후 2시"));
    r=p("27.1.6 교육");
    t("카드 연도 27.1.6",r!=null&&Casual.askLine(r).startsWith("2027년 1월 6일(수)"));
    t("올해 날짜는 연도 없이",Casual.label(ms(2026,12,20,14,0),true).startsWith("12월 20일"));
    // 기간을 뜻하는 ‘년’
    none("앞으로 3년");
    none("27년 동안 고마웠어");
    // 새 일정 말이 잘못 잡히지 않게
    none("내일 교육자료 보내줘");
    none("12월 20일 교육비 입금했어?");
    none("다음주 행사 사진 보내줄게");
    none("12/30 3시 회의록 잘 받았어");
    none("내일 2시 회의자료 보내줘");
    none("내일 회의");            // 숫자 날짜가 없으면 새 말은 약속 말이 아님
    none("교육비 입금");
    // 기존 동작
    at("다음주 목요일 2시에 안동대학교서 봐",ms(2026,12,24,14,0));
    at("12월 30일 오후 2시 미팅",ms(2026,12,30,14,0));
    System.out.println("Cal v17 java tests: "+ok+" passed, "+bad+" failed"); if(bad>0) System.exit(1);
  }}
