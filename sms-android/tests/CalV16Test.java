package kr.newniverse.sms;
import java.util.*;
/** v16: 끝나는 시간 — 끝 시각 읽기(~/-, 시·분·반, 오전/오후 생략), 병원·기관 예약 경로, 일정 변경·변경 취소 때 끝 유지, 달력에 쓰는 끝(CalLogic.endOf) */
public class CalV16Test{
  static int ok=0,bad=0;
  static void t(String n,boolean c){ if(c) ok++; else { bad++; System.out.println("FAIL "+n);} }
  static long ms(int y,int mo,int d,int h,int mi){ Calendar c=Calendar.getInstance(ApptParser.TZ); c.clear(); c.set(y,mo-1,d,h,mi,0); return c.getTimeInMillis(); }
  static final long AT=ms(2026,11,26,12,0);
  static final String SCH="0548401114";
  /** 진짜 달력(CalStore)이 쓰는 값과 같은 규칙으로 달력 칸을 흉내 냄: 시작·끝(= CalLogic.endOf) */
  static class Fake implements CalLogic.Store{ List<CalLogic.Entry> l=new ArrayList<>(); Map<Long,long[]> cal=new LinkedHashMap<>(); long seq=100;
    public List<CalLogic.Entry> load(){ List<CalLogic.Entry> r=new ArrayList<>(); for(CalLogic.Entry e:l) r.add(e.copy()); return r; }
    public void save(List<CalLogic.Entry> x){ l=new ArrayList<>(); for(CalLogic.Entry e:x) l.add(e.copy()); }
    public long insert(CalLogic.Entry e){ long id=++seq; cal.put(id,new long[]{e.start,CalLogic.endOf(e)}); return id; }
    public void update(CalLogic.Entry e){ cal.put(e.id,new long[]{e.start,CalLogic.endOf(e)}); }
    public void delete(CalLogic.Entry e){ cal.remove(e.id); } }
  static CalLogic.Out run(Fake f,String body,boolean manual){
    ApptParser.R r=ApptParser.parse(body,AT,null,SCH); if(r==null) return new CalLogic.Out();
    return CalLogic.apply(f,r,SCH,manual); }
  static long end(String body){ ApptParser.R r=ApptParser.parse(body,AT,"x",SCH); return r==null?-1:r.endMs; }
  static long start(String body){ ApptParser.R r=ApptParser.parse(body,AT,"x",SCH); return r==null?-1:r.when; }
  static String sch(String when){ return "[길주중학교]\n행사 일시: "+when; }

  public static void main(String[] a){
    // ---- 끝 시각 읽기: 일시 줄 ----
    t("콜론 16:00 ~ 18:00",end(sch("2026. 12. 5.(토) 16:00 ~ 18:00"))==ms(2026,12,5,18,0));
    t("붙여쓴 16:00~18:00",end(sch("2026. 12. 5.(토) 16:00~18:00"))==ms(2026,12,5,18,0));
    t("하이픈 16:00 - 18:00",end(sch("2026. 12. 5.(토) 16:00 - 18:00"))==ms(2026,12,5,18,0));
    t("전각 물결 16:00～18:00",end(sch("2026. 12. 5.(토) 16:00～18:00"))==ms(2026,12,5,18,0));
    t("오후 4시 ~ 오후 6시",end(sch("2026. 12. 5.(토) 오후 4시 ~ 오후 6시"))==ms(2026,12,5,18,0));
    t("16시 ~ 18시",end(sch("2026. 12. 5.(토) 16시 ~ 18시"))==ms(2026,12,5,18,0));
    t("오후 2시 ~ 4시 (오후 생략)",end(sch("2026. 12. 5.(토) 오후 2시 ~ 4시"))==ms(2026,12,5,16,0));
    t("오후 2시 30분 ~ 4시 반",end(sch("2026. 12. 5.(토) 오후 2시 30분 ~ 4시 반"))==ms(2026,12,5,16,30));
    t("오전 10시 ~ 12시 = 낮 12시",end(sch("2026. 12. 5.(토) 오전 10시 ~ 12시"))==ms(2026,12,5,12,0));
    t("오전 10시 ~ 2시 = 오후 2시",end(sch("2026. 12. 5.(토) 오전 10시 ~ 2시"))==ms(2026,12,5,14,0));
    t("오전 9시 ~ 오전 11시 30분",end(sch("2026. 12. 5.(토) 오전 9시 ~ 오전 11시 30분"))==ms(2026,12,5,11,30));
    t("9시 ~ 6시 (둘 다 생략)",end(sch("2026. 12. 5.(토) 9시 ~ 6시"))==ms(2026,12,5,18,0));
    t("부터 ~ 끝",end(sch("2026. 12. 5.(토) 16:00부터 ~ 18:00까지"))==ms(2026,12,5,18,0));
    t("끝 뒤 말 ‘까지’",end(sch("2026. 12. 5.(토) 오후 4시 ~ 6시까지"))==ms(2026,12,5,18,0));
    t("시작은 그대로",start(sch("2026. 12. 5.(토) 오후 2시 ~ 4시"))==ms(2026,12,5,14,0));
    t("끝 없음",end(sch("2026. 12. 5.(토) 16:00"))==0);
    t("끝이 시작보다 빠르면 버림",end(sch("2026. 12. 5.(토) 오후 4시 ~ 오전 3시"))==0);
    t("12시간 넘으면 버림",end(sch("2026. 12. 5.(토) 08:00 ~ 21:00"))==0);
    t("‘~ 3시간’은 끝이 아님",end(sch("2026. 12. 5.(토) 오후 2시 ~ 3시간 진행"))==0);
    t("전화번호는 끝이 아님",end(sch("2026. 12. 5.(토) 16:00 - 054-840-1114"))==0);
    t("시간 줄(시간: 16:00 ~ 18:00)",end("[길주중학교]\n○ 일시: 2026. 12. 5.(토)\n○ 시간: 16:00 ~ 18:00")==ms(2026,12,5,18,0));
    t("시간 줄(시간: 오후 4시~6시)",end("[길주중학교]\n○ 일시: 2026. 12. 5.(토)\n○ 시간: 오후 4시~6시")==ms(2026,12,5,18,0));
    t("날짜 범위(시각 없음)는 끝 없음",end(sch("2026. 12. 5.(토) ~ 12. 7.(월)"))==0);

    // ---- 병원·기관 예약(parse0) 경로 ----
    t("병원 14:00~15:00",end("[Web발신]\n[안동병원] 장준혁님 12월 5일(토) 14:00~15:00 진료 예약되었습니다")==ms(2026,12,5,15,0));
    t("병원 오후 2시 ~ 3시",end("[안동병원] 장준혁님 12월 5일(토) 오후 2시 ~ 3시 진료 예약되었습니다")==ms(2026,12,5,15,0));
    t("보건소 10:00 ~ 11:30",end("[안동시보건소] 독감 예방접종 예약 확인 12/8 10:00 ~ 11:30 방문해 주세요")==ms(2026,12,8,11,30));
    t("병원 끝 없으면 0",end("[안동병원] 장준혁님 12월 5일(토) 14:00 진료 예약되었습니다")==0);
    t("병원 시작은 그대로",start("[안동병원] 장준혁님 12월 5일(토) 14:00~15:00 진료 예약되었습니다")==ms(2026,12,5,14,0));
    ApptParser.R r=ApptParser.parse("[안동병원] 12/3 14:30 예약이 12/5 10:00~11:00로 변경되었습니다",AT,null,SCH);
    t("변경 문자의 새 끝",r!=null&&r.kind==ApptParser.CHANGE&&r.when==ms(2026,12,5,10,0)&&r.endMs==ms(2026,12,5,11,0)&&r.oldWhen==ms(2026,12,3,14,30));
    r=ApptParser.parse("[안동병원] 12/3 14:30 예약이 12/5 10:00로 변경되었습니다",AT,null,SCH);
    t("변경 문자에 끝 없음",r!=null&&r.kind==ApptParser.CHANGE&&r.endMs==0);
    r=ApptParser.parse("[안동병원] 12/3 14:30 예약이 취소되었습니다",AT,null,SCH);
    t("취소는 끝 안 읽음",r!=null&&r.kind==ApptParser.CANCEL&&r.endMs==0);

    // ---- 달력에 쓰는 끝(CalLogic.endOf) ----
    CalLogic.Entry e=new CalLogic.Entry(); e.start=ms(2026,12,5,10,0);
    t("endOf 끝·장소 없음 = 30분",CalLogic.endOf(e)==e.start+30*60000L);
    e.location="강당"; t("endOf 장소 있음 = 60분",CalLogic.endOf(e)==e.start+60*60000L);
    e.end=ms(2026,12,5,13,0); t("endOf 끝 있으면 그 끝",CalLogic.endOf(e)==ms(2026,12,5,13,0));
    e.end=e.start; t("endOf 끝=시작이면 기본",CalLogic.endOf(e)==e.start+60*60000L);

    // ---- 일정 변경 때 끝 ----
    Fake f=new Fake();
    CalLogic.Out o=run(f,sch("2026. 12. 5.(토) 16:00 ~ 18:00\n장소: 강당"),false);
    long id=o.e==null?-1:o.e.id;
    t("넣을 때 16~18",o.op.equals("add")&&f.cal.get(id)[0]==ms(2026,12,5,16,0)&&f.cal.get(id)[1]==ms(2026,12,5,18,0));
    o=run(f,"[길주중학교] 12/5 16:00 행사가 12/6 10:00로 변경되었습니다",false);
    t("변경 → 2시간 길이 유지",o.op.equals("update")&&f.cal.get(id)[0]==ms(2026,12,6,10,0)&&f.cal.get(id)[1]==ms(2026,12,6,12,0));
    t("변경 → 저장 목록 end 도 같이",f.l.get(0).end==ms(2026,12,6,12,0)&&f.l.get(0).start==ms(2026,12,6,10,0));
    CalLogic.Entry after=o.e.copy(), prev=o.prev.copy();
    CalLogic.undo(f,"update",after,prev);
    t("변경 취소 → 원래 시작·끝 복구",f.cal.get(id)[0]==ms(2026,12,5,16,0)&&f.cal.get(id)[1]==ms(2026,12,5,18,0));
    t("변경 취소 → 저장 목록도 복구",f.l.get(0).start==ms(2026,12,5,16,0)&&f.l.get(0).end==ms(2026,12,5,18,0));

    f=new Fake();
    o=run(f,"[안동시보건소] 12월 12일(토) 10:00 방문 예약 확인\n장소: 2층 예방접종실",false); id=o.e==null?-1:o.e.id;
    t("끝 없는 1시간 일정(장소) 넣기 10~11",o.op.equals("add")&&f.cal.get(id)[1]==ms(2026,12,12,11,0));
    o=run(f,"[안동시보건소] 12/12 10:00 예약이 12/13 11:00로 변경되었습니다",false);
    t("끝 없는 일정 변경 → 11~12 (30분으로 줄지 않음)",o.op.equals("update")&&f.cal.get(id)[0]==ms(2026,12,13,11,0)&&f.cal.get(id)[1]==ms(2026,12,13,12,0));
    CalLogic.undo(f,"update",o.e.copy(),o.prev.copy());
    t("끝 없는 일정 변경 취소 → 10~11",f.cal.get(id)[0]==ms(2026,12,12,10,0)&&f.cal.get(id)[1]==ms(2026,12,12,11,0));

    f=new Fake();
    o=run(f,"[안동병원] 장준혁님 12월 9일(수) 14:30 진료 예약되었습니다",false); id=o.e==null?-1:o.e.id;
    t("끝·장소 없는 일정 넣기 30분",f.cal.get(id)[1]==ms(2026,12,9,15,0));
    o=run(f,"[안동병원] 12/9 14:30 예약이 12/10 09:00로 변경되었습니다",false);
    t("끝·장소 없는 일정 변경 30분 그대로",f.cal.get(id)[0]==ms(2026,12,10,9,0)&&f.cal.get(id)[1]==ms(2026,12,10,9,30));

    f=new Fake();
    o=run(f,"[안동병원] 장준혁님 12월 9일(수) 14:00~15:30 진료 예약되었습니다",false); id=o.e==null?-1:o.e.id;
    t("병원 14:00~15:30 넣기",f.cal.get(id)[1]==ms(2026,12,9,15,30));
    o=run(f,"[안동병원] 12/9 14:00 예약이 12/10 09:00로 변경되었습니다",false);
    t("병원 변경 → 1시간 30분 유지",f.cal.get(id)[0]==ms(2026,12,10,9,0)&&f.cal.get(id)[1]==ms(2026,12,10,10,30));
    f=new Fake();
    o=run(f,"[안동병원] 장준혁님 12월 9일(수) 14:00~15:30 진료 예약되었습니다",false); id=o.e==null?-1:o.e.id;
    o=run(f,"[안동병원] 12/9 14:00 예약이 12/10 09:00~09:40로 변경되었습니다",false);
    t("변경 문자에 새 끝이 있으면 그 끝",f.cal.get(id)[1]==ms(2026,12,10,9,40));
    CalLogic.undo(f,"update",o.e.copy(),o.prev.copy());
    t("새 끝 변경도 취소하면 14:00~15:30",f.cal.get(id)[0]==ms(2026,12,9,14,0)&&f.cal.get(id)[1]==ms(2026,12,9,15,30));

    // 하루 종일 ↔ 시각 있는 일정
    f=new Fake();
    o=run(f,"[CJ대한통운] 고객님의 택배가 모레(11/28) 도착 예정입니다. 운송장 6891 2345 6789",false);
    t("택배 하루 종일 넣기",o.op.equals("add")&&o.e.allDay);

    System.out.println("Cal v16 java tests: "+ok+" passed, "+bad+" failed"); if(bad>0) System.exit(1);
  }}
