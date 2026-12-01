package kr.newniverse.clock;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;

/**
 * 알람 소리를 USAGE_ALARM 스트림으로 재생해요. 방해 금지 모드에서도
 * 알람 허용이 켜져 있으면 이 스트림은 보통 막히지 않아요.
 */
public class AlarmService extends Service {
  static final int NOTI=0xC401;
  static MediaPlayer player;
  static AudioFocusRequest focusReq;
  static boolean vibrating;
  static long curId;
  static String curKind="alarm";

  @Override public IBinder onBind(Intent i){ return null; }

  @Override public int onStartCommand(Intent i, int flags, int startId){
    long id=i==null?0:i.getLongExtra(ClockApp.EXTRA_ID,0);
    String kind=i==null?"alarm":i.getStringExtra(ClockApp.EXTRA_KIND);
    if(kind==null) kind="alarm";
    if("stop".equals(i==null?null:i.getAction())){ stopRing(this); stopSelf(); return START_NOT_STICKY; }
    curId=id; curKind=kind;
    AlarmScheduler.ensureChannels(this);
    String title="timer".equals(kind)?"타이머가 끝났어요":"알람";
    String body=labelOf(this, id, kind);
    PendingIntent full=AlarmScheduler.ringPi(this, id, kind);
    Notification.Builder b=new Notification.Builder(this, AlarmScheduler.CH_ALARM)
      .setSmallIcon(R.drawable.ic_stat)
      .setContentTitle(title)
      .setContentText(body)
      .setContentIntent(full)
      .setFullScreenIntent(full, true)
      .setOngoing(true)
      .setCategory(Notification.CATEGORY_ALARM)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setPriority(Notification.PRIORITY_MAX);
    try{ b.setColor(0xFF8F6BFF); }catch(Throwable e){}
    try{ startForeground(NOTI, b.build()); }catch(Throwable e){
      try{ startForeground(NOTI, b.build()); }catch(Throwable e2){}
    }
    startRing(this, shouldVibrate(this, id, kind));
    return START_STICKY;
  }

  static String labelOf(Context c, long id, String kind){
    if("timer".equals(kind)){
      AlarmStore.TimerState t=ClockApp.store(c).timer();
      if(t!=null && t.label!=null && !t.label.isEmpty()) return t.label;
      return "설정한 시간이 다 됐어요";
    }
    AlarmItem a=ClockApp.store(c).get(id);
    if(a==null) return "일어나요";
    return a.label==null||a.label.isEmpty()?a.timeLabel():a.timeLabel()+" · "+a.label;
  }
  static boolean shouldVibrate(Context c, long id, String kind){
    if("timer".equals(kind)) return true;
    AlarmItem a=ClockApp.store(c).get(id);
    return a==null || a.vibrate;
  }

  static synchronized void startRing(Context c, boolean vibe){
    stopSoundOnly();
    try{
      AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
      AudioAttributes aa=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setLegacyStreamType(AudioManager.STREAM_ALARM)
        .build();
      if(am!=null){
        try{
          if(Build.VERSION.SDK_INT>=26){
            focusReq=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
              .setAudioAttributes(aa).setAcceptsDelayedFocusGain(false).build();
            am.requestAudioFocus(focusReq);
          } else {
            am.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
          }
        }catch(Throwable e){}
      }
      Uri u=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
      if(u==null) u=Settings.System.DEFAULT_ALARM_ALERT_URI;
      if(u==null) u=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
      player=new MediaPlayer();
      player.setAudioAttributes(aa);
      player.setDataSource(c, u);
      player.setLooping(true);
      player.setVolume(1f,1f);
      player.prepare();
      player.start();
    }catch(Throwable e){
      try{
        android.media.Ringtone r=RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if(r!=null){
          r.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
          r.play();
        }
      }catch(Throwable e2){}
    }
    vibrating=vibe;
    if(vibe){
      try{
        Vibrator v=c.getSystemService(Vibrator.class);
        if(v!=null){
          long[] pat={0,600,400,600,400,800};
          if(Build.VERSION.SDK_INT>=26) v.vibrate(VibrationEffect.createWaveform(pat, 0),
            new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
          else v.vibrate(pat, 0);
        }
      }catch(Throwable e){}
    }
  }

  static synchronized void stopSoundOnly(){
    try{ if(player!=null){ player.stop(); player.release(); } }catch(Throwable e){}
    player=null;
    vibrating=false;
  }

  static synchronized void stopRing(Context c){
    stopSoundOnly();
    try{
      Vibrator v=c.getSystemService(Vibrator.class);
      if(v!=null) v.cancel();
    }catch(Throwable e){}
    try{
      AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
      if(am!=null){
        if(Build.VERSION.SDK_INT>=26 && focusReq!=null) am.abandonAudioFocusRequest(focusReq);
        else am.abandonAudioFocus(null);
      }
    }catch(Throwable e){}
    focusReq=null;
    try{
      android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
      if(nm!=null) nm.cancel(NOTI);
    }catch(Throwable e){}
  }

  public static void stop(Context c){
    try{ c.stopService(new Intent(c, AlarmService.class).setAction("stop")); }catch(Throwable e){}
    stopRing(c);
  }

  @Override public void onDestroy(){
    stopRing(this);
    super.onDestroy();
  }
}
