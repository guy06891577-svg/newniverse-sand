package kr.newniverse.clock;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** 스케줄 단위 시험. 실행: tests/run-jvm.sh */
public class AlarmScheduleTest {
  static int pass=0, fail=0;
  static final TimeZone TZ=TimeZone.getTimeZone("Asia/Seoul");
  static Holidays HOL;

  static void ok(String name, boolean v, String extra){
    if(v){ pass++; System.out.println("PASS "+name); }
    else { fail++; System.out.println("FAIL "+name+(extra==null?"":"  "+extra)); }
  }
  static void eq(String name, long got, long want){
    ok(name, got==want, "got="+got+" want="+want);
  }

  static long t(int y,int m,int d,int h,int min){
    Calendar c=Calendar.getInstance(TZ);
    c.clear();
    c.set(y,m-1,d,h,min,0);
    c.set(Calendar.MILLISECOND,0);
    return c.getTimeInMillis();
  }
  static AlarmItem one(int h,int min){
    AlarmItem a=new AlarmItem(); a.id=1; a.hour=h; a.minute=min; a.on=true; return a;
  }
  static AlarmItem weekly(int h,int min,int... days){
    AlarmItem a=one(h,min);
    for(int d:days) a.days.add(d);
    a.days.sort(Integer::compareTo);
    return a;
  }
  static String ymdh(long ms){
    Calendar c=Calendar.getInstance(TZ); c.setTimeInMillis(ms);
    return String.format("%04d-%02d-%02d %02d:%02d", c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH),c.get(Calendar.HOUR_OF_DAY),c.get(Calendar.MINUTE));
  }

  static void holidays(){
    ok("holidays loaded", HOL!=null && HOL.size()>0, "size="+(HOL==null?-1:HOL.size()));
    ok("2026 range", HOL.knownYear(2026) && HOL.knownYear(2028) && !HOL.knownYear(2025), null);
    ok("삼일절 2026-03-01", HOL.isHoliday(2026,3,1) && "삼일절".equals(HOL.name(2026,3,1)), HOL.name(2026,3,1));
    ok("대체공휴일 2026-03-02", HOL.isHoliday(2026,3,2), HOL.name(2026,3,2));
    ok("평일 2026-03-03 아님", !HOL.isHoliday(2026,3,3), HOL.name(2026,3,3));
    ok("노동절 2026-05-01", HOL.isHoliday(2026,5,1), HOL.name(2026,5,1));
    ok("지방선거 2026-06-03", HOL.isHoliday(2026,6,3), HOL.name(2026,6,3));
    ok("설날 연휴 둘째 날 2026-02-17", HOL.isHoliday(2026,2,17), HOL.name(2026,2,17));
  }

  static void oneshot(){
    // 2026-12-01 (화) 19:00 — 오늘 20:00 한 번 → 오늘
    AlarmItem a=one(20,0);
    long now=t(2026,12,1,19,0);
    eq("oneshot later today", AlarmSchedule.nextFire(a,now,TZ,HOL), t(2026,12,1,20,0));
    // 이미 지난 시각 → 내일
    eq("oneshot tomorrow", AlarmSchedule.nextFire(a,t(2026,12,1,20,1),TZ,HOL), t(2026,12,2,20,0));
    // 꺼짐
    a.on=false;
    eq("oneshot off", AlarmSchedule.nextFire(a,now,TZ,HOL), -1);
    a.on=true; a.firedOnce=true;
    eq("oneshot already fired", AlarmSchedule.nextFire(a,now,TZ,HOL), -1);
  }

  static void weekdayRepeat(){
    // 평일 07:00. 2026-12-01 화 08:00 → 다음 수 07:00
    AlarmItem a=weekly(7,0, Calendar.MONDAY,Calendar.TUESDAY,Calendar.WEDNESDAY,Calendar.THURSDAY,Calendar.FRIDAY);
    long n=AlarmSchedule.nextFire(a, t(2026,12,1,8,0), TZ, HOL);
    eq("weekday next wed", n, t(2026,12,2,7,0));
    // 금요일 07:01 → 다음 월요일
    n=AlarmSchedule.nextFire(a, t(2026,12,4,7,1), TZ, HOL);
    eq("weekday friday past to monday", n, t(2026,12,7,7,0));
    // 금요일 06:59 → 오늘
    n=AlarmSchedule.nextFire(a, t(2026,12,4,6,59), TZ, HOL);
    eq("weekday friday morning", n, t(2026,12,4,7,0));
    ok("days label 평일", "평일".equals(a.daysLabel()), a.daysLabel());
    AlarmItem ev=weekly(8,0, Calendar.SATURDAY, Calendar.SUNDAY);
    ok("days label 주말", "주말".equals(ev.daysLabel()), ev.daysLabel());
    AlarmItem daily=weekly(6,30,1,2,3,4,5,6,7);
    ok("days label 매일", "매일".equals(daily.daysLabel()), daily.daysLabel());
  }

  static void holidaySkip(){
    // 평일 07:00, 공휴일 건너뜀.
    // 2026-02-27(금) 08:00 이후 → 월 3/2는 대체공휴일, 화 3/3이 다음.
    AlarmItem a=weekly(7,0, Calendar.MONDAY,Calendar.TUESDAY,Calendar.WEDNESDAY,Calendar.THURSDAY,Calendar.FRIDAY);
    a.skipHoliday=true;
    long n=AlarmSchedule.nextFire(a, t(2026,2,27,8,0), TZ, HOL);
    eq("skip 3/1 sunday + 3/2 subholiday → 3/3", n, t(2026,3,3,7,0));
    ok("date is 2026-03-03 07:00", "2026-03-03 07:00".equals(ymdh(n)), ymdh(n));

    // 건너뛰기 끄면 3/2(월, 대체공휴일)에 울림
    a.skipHoliday=false;
    n=AlarmSchedule.nextFire(a, t(2026,2,27,8,0), TZ, HOL);
    eq("no skip → 3/2 대체공휴일", n, t(2026,3,2,7,0));

    // 한 번 알람, 오늘이 공휴일(2026-03-02 06:00) → 다음날 3/3
    AlarmItem once=one(7,0); once.skipHoliday=true;
    n=AlarmSchedule.nextFire(once, t(2026,3,2,6,0), TZ, HOL);
    eq("oneshot skip today holiday", n, t(2026,3,3,7,0));

    // 표에 없는 해(2035)는 건너뛰지 않음
    AlarmItem far=one(7,0); far.skipHoliday=true;
    n=AlarmSchedule.nextFire(far, t(2035,3,1,6,0), TZ, HOL);
    eq("unknown year no skip", n, t(2035,3,1,7,0));
  }

  static void snooze(){
    AlarmItem a=one(7,0);
    long now=t(2026,12,1,7,0);
    AlarmSchedule.afterSnooze(a, now);
    eq("snooze 10 min", a.snoozeUntil, now+10*60*1000L);
    eq("next is snooze", AlarmSchedule.nextFire(a, now+1000, TZ, HOL), a.snoozeUntil);
    a.snoozeMin=5;
    AlarmSchedule.afterSnooze(a, now);
    eq("snooze 5 min", a.snoozeUntil, now+5*60*1000L);
    AlarmSchedule.afterDismiss(a);
    ok("dismiss clears snooze and disables oneshot", a.snoozeUntil==0 && !a.on && a.firedOnce, null);
    eq("dismissed oneshot no next", AlarmSchedule.nextFire(a, now+1000, TZ, HOL), -1);

    AlarmItem rpt=weekly(7,0, Calendar.TUESDAY);
    long tue=t(2026,12,1,7,0); // Tuesday
    AlarmSchedule.afterSnooze(rpt, tue);
    ok("repeat stays on after snooze", rpt.on, null);
    AlarmSchedule.afterDismiss(rpt);
    ok("repeat stays on after dismiss", rpt.on && rpt.snoozeUntil==0, null);
    long next=AlarmSchedule.nextFire(rpt, tue+1000, TZ, HOL);
    eq("repeat next week after dismiss", next, t(2026,12,8,7,0));
  }

  static void rebootReschedule(){
    List<AlarmItem> all=new ArrayList<>();
    AlarmItem a=weekly(7,0, Calendar.WEDNESDAY); a.id=1; all.add(a);
    AlarmItem b=one(21,30); b.id=2; all.add(b);
    AlarmItem c=one(6,0); c.id=3; c.on=false; all.add(c);
    long now=t(2026,12,1,20,0); // Tue 20:00 — b today 21:30 is sooner than Wed 07:00
    AlarmSchedule.Plan p=AlarmSchedule.nextOf(all, now, TZ, HOL);
    ok("nextOf closest oneshot tonight", p!=null && p.item.id==2 && p.when==t(2026,12,1,21,30), p==null?"null":("id="+p.item.id+" "+ymdh(p.when)));
    List<AlarmSchedule.Plan> ups=AlarmSchedule.allUpcoming(all, now, TZ, HOL);
    ok("upcoming excludes off", ups.size()==2, "size="+ups.size());
    // after "reboot" we recompute from saved items — same results
    AlarmSchedule.Plan p2=AlarmSchedule.nextOf(all, now, TZ, HOL);
    eq("reboot same next", p2.when, p.when);
  }

  static void jsonRoundtrip(){
    AlarmItem a=weekly(6,45, Calendar.MONDAY, Calendar.FRIDAY);
    a.id=42; a.label="기상"; a.skipHoliday=true; a.snoozeMin=15; a.vibrate=false;
    AlarmItem b=AlarmItem.fromJson(a.toJson());
    ok("json id hour min", b.id==42 && b.hour==6 && b.minute==45, b.toJson());
    ok("json label days skip", "기상".equals(b.label) && b.days.equals(a.days) && b.skipHoliday && b.snoozeMin==15 && !b.vibrate, b.toJson());
  }

  public static void main(String[] args) throws Exception {
    File f;
    if(args.length>0) f=new File(args[0]);
    else {
      File here=new File("assets/holidays.json");
      f=here.isFile()?here:new File("clock-android/assets/holidays.json");
    }
    HOL=Holidays.loadFile(f);
    holidays();
    oneshot();
    weekdayRepeat();
    holidaySkip();
    snooze();
    rebootReschedule();
    jsonRoundtrip();
    System.out.println("\n"+pass+"/"+(pass+fail)+" PASS"+(fail==0?" ALL OK":" FAILED "+fail));
    if(fail>0) System.exit(1);
  }
}
