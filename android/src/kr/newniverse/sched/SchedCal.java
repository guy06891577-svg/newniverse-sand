package kr.newniverse.sched;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Reminders;
import java.util.*;

/**
 * v63 뉴니버스 로컬 달력(ACC="뉴니버스", ACCOUNT_TYPE_LOCAL) 저장 헬퍼.
 * 전화 v12(CallMemoCal)·빠른 메모·문자와 같은 로컬 달력을 함께 써서 일정이 한 곳에 모임.
 */
public final class SchedCal {
  private SchedCal(){}
  static final String ACC = "뉴니버스";
  static final String ACC_TYPE = CalendarContract.ACCOUNT_TYPE_LOCAL;
  static final TimeZone KST = TimeZone.getTimeZone("Asia/Seoul");
  static final long HOUR = 3600_000L;

  public static boolean granted(Context c){
    return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        && c.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
  }

  private static Uri asSync(Uri u){
    return u.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACC)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, ACC_TYPE).build();
  }

  public static long ensureCalId(Context c){
    Cursor q = null;
    try {
      q = c.getContentResolver().query(Calendars.CONTENT_URI, new String[]{Calendars._ID},
          Calendars.ACCOUNT_NAME + "=? AND " + Calendars.ACCOUNT_TYPE + "=?", new String[]{ACC, ACC_TYPE}, null);
      if(q != null && q.moveToFirst()) return q.getLong(0);
    } catch(Exception ignored){
    } finally {
      if(q != null) try { q.close(); } catch(Exception ignored){}
    }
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
      return u == null ? -1 : ContentUris.parseId(u);
    } catch(Exception e){
      return -1;
    }
  }

  /** 저장 결과: >0 새 이벤트 ID, 0 중복, -1 권한 없음, -2 실패 */
  public static long save(Context c, SchedParser.Draft d){
    if(!granted(c)) return -1;
    if(d == null || !d.hasDate()) return -2;
    long cid = ensureCalId(c);
    if(cid <= 0) return -2;

    long startMs, endMs;
    boolean allDay = !d.hasTime || d.hour < 0;
    if(allDay){
      Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
      u.clear();
      u.set(d.year, d.month - 1, d.day, 0, 0, 0);
      startMs = u.getTimeInMillis();
      endMs = startMs + 86400_000L;
    } else {
      Calendar cal = Calendar.getInstance(KST);
      cal.clear();
      cal.set(d.year, d.month - 1, d.day, d.hour, d.minute, 0);
      startMs = cal.getTimeInMillis();
      endMs = startMs + HOUR;
    }

    String title = (d.title == null || d.title.trim().isEmpty()) ? "일정" : d.title.trim();

    // 중복 확인 (같은 달력 + 같은 제목 + 같은 시작 시각)
    Cursor dup = null;
    try {
      dup = c.getContentResolver().query(Events.CONTENT_URI, new String[]{Events._ID},
          Events.CALENDAR_ID + "=? AND " + Events.TITLE + "=? AND " + Events.DTSTART + "=? AND " + Events.DELETED + "=0",
          new String[]{String.valueOf(cid), title, String.valueOf(startMs)}, null);
      if(dup != null && dup.moveToFirst()) return 0;
    } catch(Exception ignored){
    } finally {
      if(dup != null) try { dup.close(); } catch(Exception ignored){}
    }

    try {
      ContentValues v = new ContentValues();
      v.put(Events.CALENDAR_ID, cid);
      v.put(Events.TITLE, title);
      if(d.location != null && !d.location.trim().isEmpty()) v.put(Events.EVENT_LOCATION, d.location.trim());
      v.put(Events.DTSTART, startMs);
      v.put(Events.DTEND, endMs);
      v.put(Events.ALL_DAY, allDay ? 1 : 0);
      v.put(Events.EVENT_TIMEZONE, allDay ? "UTC" : "Asia/Seoul");
      StringBuilder desc = new StringBuilder("뉴니버스 일정 등록으로 저장했어요");
      if(d.sourceUrl != null && !d.sourceUrl.trim().isEmpty()){
        desc.append("\n").append(d.sourceUrl.trim());
      }
      v.put(Events.DESCRIPTION, desc.toString());
      Uri u = c.getContentResolver().insert(Events.CONTENT_URI, v);
      if(u == null) return -2;
      long eid = ContentUris.parseId(u);
      // 알림 1건 (종일이면 당일 오전 9시 기준 대신 전날 알림, 시간 있으면 1시간 전)
      try {
        ContentValues rv = new ContentValues();
        rv.put(Reminders.EVENT_ID, eid);
        rv.put(Reminders.MINUTES, allDay ? 15 * 60 : 60);
        rv.put(Reminders.METHOD, Reminders.METHOD_ALERT);
        c.getContentResolver().insert(Reminders.CONTENT_URI, rv);
      } catch(Exception ignored){}
      return eid;
    } catch(Exception e){
      return -2;
    }
  }
}
