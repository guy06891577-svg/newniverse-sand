package kr.newniverse.clock;

import android.content.Context;
import java.io.InputStream;
import java.util.TimeZone;

/** 공휴일 표·저장소를 한 곳에서 열어 둬요. */
final class ClockApp {
  static final String ACTION_ALARM="kr.newniverse.clock.FIRE_ALARM";
  static final String ACTION_TIMER="kr.newniverse.clock.FIRE_TIMER";
  static final String EXTRA_ID="id";
  static final String EXTRA_KIND="kind"; // alarm | timer
  static final TimeZone TZ=TimeZone.getTimeZone("Asia/Seoul");
  static final Object LOCK=new Object();
  static Holidays HOL;

  static Holidays holidays(Context c){
    synchronized(LOCK){
      if(HOL!=null) return HOL;
      try(InputStream in=c.getAssets().open("holidays.json")){
        HOL=Holidays.load(in);
      }catch(Exception e){ HOL=new Holidays(); }
      return HOL;
    }
  }
  static AlarmStore store(Context c){ return new AlarmStore(c); }
}
