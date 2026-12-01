package kr.newniverse.clock;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * 알람이 다음에 울릴 시각을 계산해요. 안드로이드 API 없이 시험할 수 있어요.
 *
 * 다음 버전 메모: 「111번 오기 10분 전」처럼 버스 도착에 맞춘 알람은 아직 넣지 않아요.
 * 음력 생신·기일 알림은 메모 앱이 맡으니 여기서는 만들지 않아요.
 */
final class AlarmSchedule {
  static final long DAY=24L*60*60*1000;
  /** 표 밖이거나 공휴일만 있는 요일만 켜져 있어 2년을 넘기면 포기 */
  static final int MAX_LOOKAHEAD_DAYS=800;

  static int ymdOf(Calendar c){
    return c.get(Calendar.YEAR)*10000+(c.get(Calendar.MONTH)+1)*100+c.get(Calendar.DAY_OF_MONTH);
  }

  static Calendar cal(TimeZone tz, long now){
    Calendar c=Calendar.getInstance(tz==null?TimeZone.getDefault():tz);
    c.setTimeInMillis(now);
    return c;
  }

  static long atHourMin(Calendar proto, int hour, int minute){
    Calendar c=(Calendar)proto.clone();
    c.set(Calendar.HOUR_OF_DAY, hour);
    c.set(Calendar.MINUTE, minute);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    return c.getTimeInMillis();
  }

  static boolean dayOn(AlarmItem a, int calDow){
    if(a.days.isEmpty()) return true;
    return a.days.contains(calDow);
  }

  static boolean skip(AlarmItem a, Holidays hol, Calendar c){
    if(!a.skipHoliday || hol==null) return false;
    int y=c.get(Calendar.YEAR);
    if(!hol.knownYear(y)) return false; // 표에 없는 해는 건너뛰지 않음
    return hol.isHoliday(y, c.get(Calendar.MONTH)+1, c.get(Calendar.DAY_OF_MONTH));
  }

  /**
   * 다음 울림 시각(밀리초). 꺼져 있거나 한 번 알람이 이미 쓰였으면 -1.
   * 다시 알림(snoozeUntil)이 아직 남았으면 그 시각.
   */
  static long nextFire(AlarmItem a, long now, TimeZone tz, Holidays hol){
    if(a==null || !a.on) return -1;
    if(a.snoozeUntil>now) return a.snoozeUntil;
    if(!a.repeats() && a.firedOnce && a.snoozeUntil<=0) return -1;
    Calendar c=cal(tz, now);
    // 오늘 이 시각이 아직 안 지났으면 오늘부터, 지났으면 내일부터
    long todayAt=atHourMin(c, a.hour, a.minute);
    int startOff=todayAt>now?0:1;
    for(int i=startOff;i<=MAX_LOOKAHEAD_DAYS;i++){
      Calendar d=cal(tz, now);
      d.add(Calendar.DATE, i);
      if(!dayOn(a, d.get(Calendar.DAY_OF_WEEK))) continue;
      if(skip(a, hol, d)) continue;
      long t=atHourMin(d, a.hour, a.minute);
      if(t>now) return t;
    }
    return -1;
  }

  static long snoozeTo(AlarmItem a, long now){
    int m=a==null?10:Math.max(1, Math.min(60, a.snoozeMin<=0?10:a.snoozeMin));
    return now+m*60L*1000L;
  }

  /** 울린 뒤 상태 갱신: 한 번 알람은 끄고, 다시 알림은 지움. 반복은 그대로 켜 둠. */
  static void afterDismiss(AlarmItem a){
    if(a==null) return;
    a.snoozeUntil=0;
    if(!a.repeats()){ a.on=false; a.firedOnce=true; }
  }

  static void afterSnooze(AlarmItem a, long now){
    if(a==null) return;
    a.snoozeUntil=snoozeTo(a, now);
  }

  static final class Plan {
    final AlarmItem item;
    final long when;
    Plan(AlarmItem item, long when){ this.item=item; this.when=when; }
  }

  /** 켜진 알람 중 가장 가까운 것(같으면 id가 작은 쪽). 없으면 null. */
  static Plan nextOf(List<AlarmItem> all, long now, TimeZone tz, Holidays hol){
    Plan best=null;
    if(all==null) return null;
    for(AlarmItem a:all){
      long t=nextFire(a, now, tz, hol);
      if(t<=0) continue;
      if(best==null || t<best.when || (t==best.when && a.id<best.item.id)) best=new Plan(a,t);
    }
    return best;
  }

  static List<Plan> allUpcoming(List<AlarmItem> all, long now, TimeZone tz, Holidays hol){
    List<Plan> out=new ArrayList<>();
    if(all==null) return out;
    for(AlarmItem a:all){
      long t=nextFire(a, now, tz, hol);
      if(t>0) out.add(new Plan(a,t));
    }
    out.sort((x,y)->{ int c=Long.compare(x.when,y.when); return c!=0?c:Long.compare(x.item.id,y.item.id); });
    return out;
  }
}
