package kr.newniverse.clock;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 잠금 화면 위에 뜨는 알람 화면. 끄기 · 다시 알림. */
public class AlarmActivity extends Activity {
  long id;
  String kind="alarm";
  boolean handled;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    turnOn();
    Intent in=getIntent();
    if(in!=null){
      id=in.getLongExtra(ClockApp.EXTRA_ID,0);
      String k=in.getStringExtra(ClockApp.EXTRA_KIND);
      if(k!=null) kind=k;
    }
    build();
    // 서비스가 이미 소리를 내고 있으면 그대로, 아니면 여기서도 시작
    try{
      Intent svc=new Intent(this, AlarmService.class).putExtra(ClockApp.EXTRA_ID,id).putExtra(ClockApp.EXTRA_KIND,kind);
      if(android.os.Build.VERSION.SDK_INT>=26) startForegroundService(svc); else startService(svc);
    }catch(Throwable e){}
  }

  void turnOn(){
    if(Build.VERSION.SDK_INT>=27){
      setShowWhenLocked(true);
      setTurnScreenOn(true);
    } else {
      getWindow().addFlags(
        WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
    }
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON);
    try{
      if(Build.VERSION.SDK_INT>=27){
        KeyguardManager km=getSystemService(KeyguardManager.class);
        // 잠금은 풀지 않아요. 끄기·다시 알림만 하면 됩니다.
        if(km!=null){ /* no requestDismissKeyguard */ }
      }
    }catch(Throwable e){}
  }

  void build(){
    getWindow().getDecorView().setBackgroundColor(0xFF05040F);
    float d=getResources().getDisplayMetrics().density;
    int pad=(int)(28*d);
    LinearLayout root=new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER);
    root.setPadding(pad, pad+(int)(24*d), pad, pad);
    root.setBackgroundColor(0xFF05040F);

    String title="timer".equals(kind)?"타이머가 끝났어요":"알람";
    String sub=AlarmService.labelOf(this, id, kind);
    String time=new SimpleDateFormat("HH:mm", Locale.KOREA).format(new Date());

    TextView tTime=tv(time, 88, true, 0xFFF3F1FF);
    tTime.setLetterSpacing(-0.04f);
    TextView tTitle=tv(title, 22, true, 0xFF6FD3FF);
    TextView tSub=tv(sub, 20, false, 0xD9E2DEFF);
    tSub.setPadding(0,(int)(8*d),0,(int)(36*d));

    root.addView(tTitle);
    root.addView(tTime);
    root.addView(tSub);

    boolean canSnooze=!"timer".equals(kind);
    LinearLayout row=new LinearLayout(this);
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setGravity(Gravity.CENTER);
    if(canSnooze){
      int mins=10;
      try{ AlarmItem a=ClockApp.store(this).get(id); if(a!=null && a.snoozeMin>0) mins=a.snoozeMin; }catch(Throwable e){}
      View snooze=btn("다시 알림\n"+mins+"분 뒤", 0x338F6BFF, 0xFFC9B8FF, v->snooze());
      LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0, (int)(92*d), 1);
      lp.rightMargin=(int)(10*d);
      row.addView(snooze, lp);
    }
    View off=btn("끄기", 0x336FD3FF, 0xFFF3F1FF, v->dismiss());
    LinearLayout.LayoutParams lp2=new LinearLayout.LayoutParams(0, (int)(92*d), 1);
    row.addView(off, lp2);
    root.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

    TextView hint=tv(canSnooze?"잠금을 풀지 않고 끌 수 있어요":"잠금을 풀지 않고 끌 수 있어요", 14, false, 0x8AE2DEFF);
    hint.setPadding(0,(int)(22*d),0,0);
    root.addView(hint);
    setContentView(root);
  }

  TextView tv(String t, float sp, boolean bold, int color){
    TextView v=new TextView(this);
    v.setText(t);
    v.setTextColor(color);
    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    v.setGravity(Gravity.CENTER);
    v.setTypeface(Typeface.create("sans-serif-medium", bold?Typeface.BOLD:Typeface.NORMAL));
    return v;
  }
  View btn(String t, int bg, int fg, View.OnClickListener fn){
    TextView v=new TextView(this);
    v.setText(t);
    v.setTextColor(fg);
    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
    v.setGravity(Gravity.CENTER);
    v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    v.setBackground(pill(bg));
    v.setOnClickListener(fn);
    return v;
  }
  android.graphics.drawable.GradientDrawable pill(int bg){
    android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();
    g.setColor(bg);
    g.setStroke(2, 0x38FFFFFF);
    g.setCornerRadius(40 * getResources().getDisplayMetrics().density);
    return g;
  }

  void snooze(){
    if(handled) return; handled=true;
    try{
      AlarmStore s=ClockApp.store(this);
      AlarmItem a=s.get(id);
      if(a!=null){
        AlarmSchedule.afterSnooze(a, System.currentTimeMillis());
        s.upsert(a);
      }
    }catch(Throwable e){}
    AlarmService.stop(this);
    try{ AlarmScheduler.reschedule(this); }catch(Throwable e){}
    finish();
  }
  void dismiss(){
    if(handled) return; handled=true;
    try{
      if("alarm".equals(kind)){
        AlarmStore s=ClockApp.store(this);
        AlarmItem a=s.get(id);
        if(a!=null){
          AlarmSchedule.afterDismiss(a);
          s.upsert(a);
        }
      } else {
        ClockApp.store(this).clearTimer();
      }
    }catch(Throwable e){}
    AlarmService.stop(this);
    try{ AlarmScheduler.reschedule(this); }catch(Throwable e){}
    finish();
  }

  @Override public void onBackPressed(){ /* 실수로 뒤로 가 소리가 꺼지지 않게, 끄기를 누르도록 */ }
  @Override protected void onDestroy(){
    // 화면만 내려가고 끄기를 안 눌렀으면 서비스가 계속 울려요.
    super.onDestroy();
  }
}
