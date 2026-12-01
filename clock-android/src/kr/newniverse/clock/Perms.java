package kr.newniverse.clock;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import org.json.JSONObject;

/** 알람이 잘 울리려면 필요한 허락 상태를 한 번에 모아요. */
final class Perms {
  static boolean notif(Context c){
    if(Build.VERSION.SDK_INT<33) return true;
    return c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
  }
  static boolean exact(Context c){ return AlarmScheduler.canExact(c); }
  static boolean fullScreen(Context c){
    if(Build.VERSION.SDK_INT<34) return true;
    try{
      NotificationManager nm=c.getSystemService(NotificationManager.class);
      return nm!=null && nm.canUseFullScreenIntent();
    }catch(Throwable e){ return true; }
  }
  static boolean batteryIgnored(Context c){
    try{
      PowerManager pm=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
      return pm!=null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }catch(Throwable e){ return false; }
  }
  /** 방해 금지 모드에서 알람 소리가 허용되는지 */
  static boolean dndAllowsAlarms(Context c){
    try{
      NotificationManager nm=c.getSystemService(NotificationManager.class);
      if(nm==null) return true;
      int f=nm.getCurrentInterruptionFilter();
      if(f==NotificationManager.INTERRUPTION_FILTER_ALL || f==0) return true;
      if(f==NotificationManager.INTERRUPTION_FILTER_ALARMS || f==NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return true;
      NotificationManager.Policy p=nm.getNotificationPolicy();
      if(p==null) return true;
      return (p.priorityCategories & NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS)!=0;
    }catch(Throwable e){ return true; }
  }
  static int dndFilter(Context c){
    try{
      NotificationManager nm=c.getSystemService(NotificationManager.class);
      return nm==null?0:nm.getCurrentInterruptionFilter();
    }catch(Throwable e){ return 0; }
  }
  static String json(Context c){
    JSONObject o=new JSONObject();
    try{
      o.put("notif", notif(c));
      o.put("exact", exact(c));
      o.put("fullScreen", fullScreen(c));
      o.put("batteryIgnored", batteryIgnored(c));
      o.put("dndAllowsAlarms", dndAllowsAlarms(c));
      o.put("dndFilter", dndFilter(c));
      o.put("method", AlarmScheduler.lastMethod==null?"":AlarmScheduler.lastMethod);
    }catch(Exception e){}
    return o.toString();
  }
}
