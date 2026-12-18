package kr.newniverse.coupon;

import android.app.*;
import android.content.*;
import android.os.Build;
import java.util.*;

/**
 * 쿠폰 만료 7일 전 · 1일 전 오전 10시 알림.
 * CalAlarm과 같은 setAndAllowWhileIdle 방식을 써서 정확한 알람 권한이 필요 없어요.
 * 폰을 다시 켜거나 앱을 업데이트하면 자동으로 다시 걸고, 알림을 누르면 해당 쿠폰 매장 화면이 바로 열려요.
 */
public class CouponAlarm extends BroadcastReceiver {
  static final String PREF = "nv_coupon_alarm", KEY_DONE = "done", CH = "nv_coupon";
  static final String ACT = "kr.newniverse.launcher.COUPON_ALARM";
  static final long LATE_MS = 18L * 3600 * 1000;

  static final class Ev {
    final String key, couponId, title, body;
    final long at;
    Ev(String key, String couponId, long at, String title, String body){
      this.key = key; this.couponId = couponId; this.at = at; this.title = title; this.body = body;
    }
  }

  static SharedPreferences sp(Context c){ return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }
  static Set<String> done(Context c){ return new HashSet<>(sp(c).getStringSet(KEY_DONE, new HashSet<String>())); }

  static List<Ev> buildEvents(Context c){
    List<Ev> out = new ArrayList<>();
    CouponStore store = new CouponStore(c.getFilesDir());
    for(CouponStore.Coupon cp : store.list()){
      if(cp.used || cp.expiry == null || cp.expiry.length() != 10) continue;
      long at7 = notifyTimeMs(cp.expiry, -7);
      long at1 = notifyTimeMs(cp.expiry, -1);
      String disp = CouponParser.formatDisplayDate(cp.expiry);
      if(at7 > 0){
        out.add(new Ev(cp.id + ":7d:" + cp.expiry, cp.id, at7,
            "쿠폰 만료 7일 전 · " + cp.title,
            disp + "까지 쓸 수 있어요. 눌러서 바코드를 확인하세요."));
      }
      if(at1 > 0){
        out.add(new Ev(cp.id + ":1d:" + cp.expiry, cp.id, at1,
            "쿠폰 내일 만료 · " + cp.title,
            disp + "까지예요. 잊지 말고 써 주세요."));
      }
    }
    return out;
  }

  /** expiry(YYYY-MM-DD)에서 deltaDays 만큼 이동한 날의 오전 10:00 밀리초 */
  static long notifyTimeMs(String ymd, int deltaDays){
    try{
      int y = Integer.parseInt(ymd.substring(0, 4));
      int m = Integer.parseInt(ymd.substring(5, 7));
      int d = Integer.parseInt(ymd.substring(8, 10));
      if(!CouponParser.validDate(y, m, d)) return -1;
      Calendar cal = Calendar.getInstance();
      cal.clear();
      cal.set(y, m - 1, d, 10, 0, 0);
      cal.add(Calendar.DAY_OF_MONTH, deltaDays);
      return cal.getTimeInMillis();
    }catch(Exception e){ return -1; }
  }

  public static void schedule(Context c){
    try{
      AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
      if(am == null) return;
      PendingIntent pi = pending(c);
      long now = System.currentTimeMillis();
      long next = Long.MAX_VALUE;
      Set<String> sent = done(c);
      for(Ev e : buildEvents(c)){
        if(sent.contains(e.key)) continue;
        if(e.at > now && e.at < next) next = e.at;
      }
      am.cancel(pi);
      if(next != Long.MAX_VALUE){
        if(Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
        else am.set(AlarmManager.RTC_WAKEUP, next, pi);
      }
    }catch(Exception ignored){}
  }

  static PendingIntent pending(Context c){
    Intent i = new Intent(c, CouponAlarm.class).setAction(ACT);
    return PendingIntent.getBroadcast(c, 6201, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static int fire(Context c){
    int count = 0;
    try{
      long now = System.currentTimeMillis();
      Set<String> sent = done(c);
      Set<String> keep = new HashSet<>();
      NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
      for(Ev e : buildEvents(c)){
        if(e.at > now + 86400_000L * 400) continue;
        if(e.at <= now && now - e.at <= LATE_MS && !sent.contains(e.key)){
          if(post(c, nm, e)) count++;
          sent.add(e.key);
        }
        if(sent.contains(e.key) && now - e.at < 14 * 86400_000L) keep.add(e.key);
      }
      sp(c).edit().putStringSet(KEY_DONE, keep).apply();
    }catch(Exception ignored){}
    schedule(c);
    return count;
  }

  static boolean post(Context c, NotificationManager nm, Ev e){
    try{
      if(nm == null) return false;
      if(Build.VERSION.SDK_INT >= 26){
        NotificationChannel ch = new NotificationChannel(CH, "쿠폰 만료 알림", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("저장한 기프티콘·쿠폰의 만료 7일 전과 1일 전 오전 10시 알림");
        nm.createNotificationChannel(ch);
      }
      Intent open = new Intent(c, CouponActivity.class);
      open.putExtra(CouponActivity.EXTRA_COUPON_ID, e.couponId);
      open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      PendingIntent pi = PendingIntent.getActivity(c, (e.couponId.hashCode() & 0x7FFF) + 6300, open,
          PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
      Notification.Builder b = Build.VERSION.SDK_INT >= 26
          ? new Notification.Builder(c, CH)
          : new Notification.Builder(c);
      b.setSmallIcon(c.getApplicationInfo().icon)
          .setContentTitle(e.title)
          .setContentText(e.body)
          .setAutoCancel(true)
          .setWhen(e.at)
          .setShowWhen(true)
          .setContentIntent(pi);
      nm.notify(e.key.hashCode(), b.build());
      return true;
    }catch(Exception ex){ return false; }
  }

  @Override public void onReceive(Context c, Intent i){
    try{ fire(c); }catch(Exception ignored){}
  }
}
