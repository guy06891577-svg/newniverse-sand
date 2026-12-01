package kr.newniverse.clock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 폰을 껐다 켜거나, 앱을 덮어 깔거나, 시각·시간대가 바뀌면 알람을 다시 걸어요. */
public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i){
    try{
      AlarmStore s=ClockApp.store(c);
      AlarmStore.TimerState t=s.timer();
      long now=System.currentTimeMillis();
      if(t!=null && t.running && t.deadline>0 && t.deadline<=now){
        // 재부팅 사이에 타이머가 끝났으면 바로 울려 요
        try{
          Intent act=new Intent(c, AlarmActivity.class)
            .putExtra(ClockApp.EXTRA_ID, t.id)
            .putExtra(ClockApp.EXTRA_KIND, "timer")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
          c.startActivity(act);
        }catch(Throwable e){}
        s.clearTimer();
      }
      AlarmScheduler.reschedule(c);
    }catch(Throwable e){}
  }
}
