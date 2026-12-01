package kr.newniverse.clock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** 알람·타이머 시각이 되면 소리 서비스와 잠금 화면 위 창을 열어요. */
public class AlarmReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent i){
    if(i==null) return;
    String kind=i.getStringExtra(ClockApp.EXTRA_KIND);
    if(kind==null){
      String act=i.getAction();
      if(ClockApp.ACTION_TIMER.equals(act)) kind="timer";
      else kind="alarm";
    }
    long id=i.getLongExtra(ClockApp.EXTRA_ID, 0);
    try{
      Intent svc=new Intent(c, AlarmService.class)
        .putExtra(ClockApp.EXTRA_ID, id)
        .putExtra(ClockApp.EXTRA_KIND, kind);
      if(Build.VERSION.SDK_INT>=26) c.startForegroundService(svc);
      else c.startService(svc);
    }catch(Throwable e){}
    try{
      Intent act=new Intent(c, AlarmActivity.class)
        .putExtra(ClockApp.EXTRA_ID, id)
        .putExtra(ClockApp.EXTRA_KIND, kind)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NO_USER_ACTION);
      c.startActivity(act);
    }catch(Throwable e){}
    // 다음 알람을 바로 다시 걸면 같은 시각에 또 울릴 수 있으니,
    // 울리는 쪽(끄기·다시 알림)에서 상태를 바꾼 뒤에 다시 걸어요.
    // 타이머는 여기서 끝냄.
    try{
      if("timer".equals(kind)){
        AlarmStore s=ClockApp.store(c);
        s.clearTimer();
      }
    }catch(Throwable e){}
  }
}
