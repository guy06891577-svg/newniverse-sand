package kr.newniverse.phone;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import java.util.*;

/**
 * v12 통화 복창 메모에서 잡힌 날짜·시간을 폰 달력(「뉴니버스」 로컬 달력)에 넣어요.
 * 뉴니버스 빠른 메모·문자와 같은 「뉴니버스」 로컬 달력을 찾아 쓰고, 없으면 만들어 한 달력에 모이게 해요.
 */
final class CallMemoCal {
  private CallMemoCal(){}
  static final String ACC = "뉴니버스";
  static final String ACC_TYPE = CalendarContract.ACCOUNT_TYPE_LOCAL;
  static final long HOUR = 3600_000L;

  interface Backend {
    long calId(boolean create);
    long insert(String title, String location, long start, long end, boolean allDay, String desc);
    String err();
  }
  static Backend io;

  static boolean granted(Context c){
    return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        && c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
  }

  static Backend io(Context c){ return io != null ? io : new Android(c); }

  static Uri asSync(Uri u){
    return u.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACC)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, ACC_TYPE).build();
  }

  static long utcMidnight(long localMs, TimeZone tz){
    Calendar c = Calendar.getInstance(tz == null ? TimeZone.getTimeZone("Asia/Seoul") : tz);
    c.setTimeInMillis(localMs);
    Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    u.clear();
    u.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH), 0, 0, 0);
    return u.getTimeInMillis();
  }

  static final class Android implements Backend {
    final Context c;
    String err = "";
    Android(Context c){ this.c = c.getApplicationContext(); }
    @Override public String err(){ return err; }

    @Override public long calId(boolean create){
      err = "";
      Cursor q = null;
      try {
        q = c.getContentResolver().query(Calendars.CONTENT_URI, new String[]{Calendars._ID},
            Calendars.ACCOUNT_NAME + "=? AND " + Calendars.ACCOUNT_TYPE + "=?", new String[]{ACC, ACC_TYPE}, null);
        if(q != null && q.moveToFirst()) return q.getLong(0);
      } catch(Exception e){ err = "cal:" + e.getClass().getSimpleName(); }
      finally { if(q != null) try { q.close(); } catch(Exception e){} }
      if(!create) return -1;
      try {
        ContentValues v = new ContentValues();
        v.put(Calendars.ACCOUNT_NAME, ACC);
        v.put(Calendars.ACCOUNT_TYPE, ACC_TYPE);
        v.put(Calendars.NAME, "newniverse");
        v.put(Calendars.CALENDAR_DISPLAY_NAME, "뉴니버스");
        v.put(Calendars.CALENDAR_COLOR, 0xFF8F6BFF);
        v.put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER);
        v.put(Calendars.OWNER_ACCOUNT, ACC);
        v.put(Calendars.SYNC_EVENTS, 1);
        v.put(Calendars.VISIBLE, 1);
        v.put(Calendars.CALENDAR_TIME_ZONE, "Asia/Seoul");
        Uri u = c.getContentResolver().insert(asSync(Calendars.CONTENT_URI), v);
        if(u == null){ err = "nocal"; return -1; }
        return ContentUris.parseId(u);
      } catch(Exception e){ err = "cal:" + e.getClass().getSimpleName(); return -1; }
    }

    @Override public long insert(String title, String location, long start, long end, boolean allDay, String desc){
      err = "";
      try {
        long cid = calId(true);
        if(cid <= 0){ if(err.isEmpty()) err = "nocal"; return -1; }
        ContentValues v = new ContentValues();
        v.put(Events.CALENDAR_ID, cid);
        v.put(Events.TITLE, title == null || title.isEmpty() ? "통화 일정" : title);
        v.put(Events.DESCRIPTION, desc == null || desc.isEmpty() ? "통화 메모에서 넣었어요 · 뉴니버스 전화" : desc);
        if(location != null && !location.isEmpty()) v.put(Events.EVENT_LOCATION, location);
        if(allDay){
          long s = utcMidnight(start, TimeZone.getDefault());
          v.put(Events.DTSTART, s);
          v.put(Events.DTEND, s + 24L * 3600_000L);
          v.put(Events.ALL_DAY, 1);
          v.put(Events.EVENT_TIMEZONE, "UTC");
        } else {
          long en = end > start ? end : start + HOUR;
          v.put(Events.DTSTART, start);
          v.put(Events.DTEND, en);
          v.put(Events.ALL_DAY, 0);
          v.put(Events.EVENT_TIMEZONE, "Asia/Seoul");
        }
        Uri u = c.getContentResolver().insert(Events.CONTENT_URI, v);
        if(u == null){ err = "noevent"; return -1; }
        return ContentUris.parseId(u);
      } catch(Exception e){ err = "ev:" + e.getClass().getSimpleName(); return -1; }
    }
  }

  static long insertMemo(Context c, String who, String memoText, MemoParser.Parsed p){
    if(p == null || !p.hasTime || p.whenMs <= 0) return -1;
    String shortMemo = MemoRules.snippet(memoText, 40);
    String title = (who != null && !who.trim().isEmpty()) ? (who.trim() + " · " + shortMemo) : shortMemo;
    String desc = "통화 메모에서 넣었어요 · 뉴니버스 전화\n" + (memoText == null ? "" : memoText.trim());
    return io(c).insert(title, p.place, p.whenMs, p.allDay ? 0 : p.whenMs + HOUR, p.allDay, desc);
  }
}
