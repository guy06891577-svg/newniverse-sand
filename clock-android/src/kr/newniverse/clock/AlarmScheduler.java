package kr.newniverse.clock;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.util.List;

/**
 * 정확한 알람(setAlarmClock)으로 다음 울림을 걸어요.
 * 한 번에 가장 가까운 알람·타이머만 걸어 두고, 울리면 다음 것을 다시 걸어요.
 */
final class AlarmScheduler {
  static final String CH_ALARM="clock_alarm_v1";
  static final String CH_STATUS="clock_status_v1";
  static final int REQ_ALARM=0xC101;
  static final int REQ_TIMER=0xC102;
  static final int REQ_SHOW=0xC201;
  static final int NOTI_STATUS=0xC301;
  static String lastMethod="";

  static AlarmManager am(Context c){ return (AlarmManager)c.getSystemService(Context.ALARM_SERVICE); }

  static boolean canExact(Context c){
    if(Build.VERSION.SDK_INT<31) return true;
    try{ AlarmManager a=am(c); return a!=null && a.canScheduleExactAlarms(); }catch(Throwable e){ return true; }
  }

  static PendingIntent alarmPi(Context c, long id, String kind){
    Intent i=new Intent(ClockApp.ACTION_ALARM.equals(kind)?ClockApp.ACTION_ALARM:kind)
      .setComponent(new ComponentName(c, AlarmReceiver.class))
      .putExtra(ClockApp.EXTRA_ID, id)
      .putExtra(ClockApp.EXTRA_KIND, kind);
    int req="timer".equals(kind)?REQ_TIMER:REQ_ALARM;
    return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  }

  static PendingIntent showPi(Context c){
    Intent i=new Intent(c, MainActivity.class).setAction(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    return PendingIntent.getActivity(c, REQ_SHOW, i, PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  }

  static PendingIntent ringPi(Context c, long id, String kind){
    Intent i=new Intent(c, AlarmActivity.class)
      .putExtra(ClockApp.EXTRA_ID, id)
      .putExtra(ClockApp.EXTRA_KIND, kind)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NO_USER_ACTION);
    int req="timer".equals(kind)?0xC211:0xC210;
    return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  }

  /** 켜진 알람·타이머를 다시 계산해 정확한 알람을 걸어요. 재부팅·시간 변경 뒤에도 이걸 불러요. */
  static int reschedule(Context c){
    lastMethod="";
    AlarmManager a=am(c); if(a==null) return 0;
    // 이전 것을 지움
    try{ a.cancel(alarmPi(c,0,"alarm")); }catch(Throwable e){}
    try{ a.cancel(alarmPi(c,0,"timer")); }catch(Throwable e){}
    AlarmStore s=ClockApp.store(c);
    Holidays hol=ClockApp.holidays(c);
    long now=System.currentTimeMillis();
    AlarmSchedule.Plan next=AlarmSchedule.nextOf(s.all(), now, ClockApp.TZ, hol);
    AlarmStore.TimerState t=s.timer();
    long timerAt=(t!=null && t.running && t.deadline>now)?t.deadline:-1;
    int n=0;
    if(next!=null){ if(setClock(c, a, next.when, next.item.id, "alarm", next.item.timeLabel()+(next.item.label.isEmpty()?"":" · "+next.item.label))) n++; }
    if(timerAt>0){ if(setClock(c, a, timerAt, t.id<=0?1:t.id, "timer", t.label==null||t.label.isEmpty()?"타이머":t.label)) n++; }
    return n;
  }

  static boolean setClock(Context c, AlarmManager a, long when, long id, String kind, String label){
    if(when<=System.currentTimeMillis()) return false;
    PendingIntent p=alarmPi(c, id, kind);
    try{
      if(canExact(c)){
        try{
          AlarmManager.AlarmClockInfo info=new AlarmManager.AlarmClockInfo(when, showPi(c));
          a.setAlarmClock(info, p);
          lastMethod="setAlarmClock";
          return true;
        }catch(SecurityException se){
          try{ a.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); lastMethod="setExactAndAllowWhileIdle"; return true; }
          catch(SecurityException se2){
            a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); lastMethod="setAndAllowWhileIdle"; return true;
          }
        }
      } else {
        a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); lastMethod="setAndAllowWhileIdle"; return true;
      }
    }catch(Throwable e){ lastMethod=""; return false; }
  }

  static void cancelAll(Context c){
    AlarmManager a=am(c); if(a==null) return;
    try{ a.cancel(alarmPi(c,0,"alarm")); }catch(Throwable e){}
    try{ a.cancel(alarmPi(c,0,"timer")); }catch(Throwable e){}
  }

  static void ensureChannels(Context c){
    if(Build.VERSION.SDK_INT<26) return;
    NotificationManager nm=c.getSystemService(NotificationManager.class); if(nm==null) return;
    NotificationChannel alarm=new NotificationChannel(CH_ALARM, "알람", NotificationManager.IMPORTANCE_HIGH);
    alarm.setDescription("설정한 시각에 깨워 줘요");
    alarm.enableVibration(true);
    alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    alarm.setBypassDnd(true);
    try{
      Uri sound=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
      if(sound==null) sound=Settings.System.DEFAULT_ALARM_ALERT_URI;
      AudioAttributes aa=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
      alarm.setSound(sound, aa);
    }catch(Throwable e){}
    nm.createNotificationChannel(alarm);
    NotificationChannel st=new NotificationChannel(CH_STATUS, "시계 안내", NotificationManager.IMPORTANCE_LOW);
    st.setDescription("다음 알람 안내");
    st.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
    nm.createNotificationChannel(st);
  }

  static Intent exactSettings(Context c){
    if(Build.VERSION.SDK_INT>=31)
      return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:"+c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    return appInfo(c);
  }
  static Intent notifSettings(Context c){
    return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }
  static Intent batterySettings(Context c){
    try{ return new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }
    catch(Throwable e){ return appInfo(c); }
  }
  static Intent fullScreenSettings(Context c){
    if(Build.VERSION.SDK_INT>=34){
      try{ return new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).setData(Uri.parse("package:"+c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }
      catch(Throwable e){}
    }
    return appInfo(c);
  }
  static Intent dndSettings(Context c){
    try{ return new Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }
    catch(Throwable e){ return new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); }
  }
  static Intent appInfo(Context c){
    return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:"+c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }
}
