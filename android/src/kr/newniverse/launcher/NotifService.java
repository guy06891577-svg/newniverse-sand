package kr.newniverse.launcher;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;

/** v29 알림 배지·미리보기. 알림 내용은 이 폰 안(런처 화면)에서만 보여 주고 밖으로 보내지 않음. */
public class NotifService extends NotificationListenerService {
  static volatile NotifService inst;
  static volatile Runnable onChange;
  @Override public void onListenerConnected(){ inst=this; connectedAt=System.currentTimeMillis(); fire(); }
  @Override public void onListenerDisconnected(){ inst=null; fire(); }
  @Override public void onDestroy(){ inst=null; super.onDestroy(); }
  static volatile long connectedAt, postedCount, lastPostedAt;
  @Override public void onNotificationPosted(StatusBarNotification s){ onNotificationPosted(s,null); }
  // v49: 운전 모드면 여기서 바로 읽음. v50: 방해 금지가 막은 알림(Ranking.matchesInterruptionFilter=false)도 리스너에는 오므로 읽고, 진단에만 적음
  @Override public void onNotificationPosted(StatusBarNotification s,RankingMap rm){ postedCount++; lastPostedAt=System.currentTimeMillis();
    boolean blocked=false;
    try{ if(rm!=null&&s!=null){ Ranking r=new Ranking(); if(rm.getRanking(s.getKey(),r)) blocked=!r.matchesInterruptionFilter(); } }catch(Exception e){}
    DriveReader.onPosted(this,s,blocked); fire(); }
  @Override public void onNotificationRemoved(StatusBarNotification s){ fire(); }
  static void fire(){ Runnable r=onChange; if(r!=null) r.run(); }

  static boolean counts(StatusBarNotification s){
    Notification n=s.getNotification(); if(n==null) return false;
    if((n.flags&Notification.FLAG_GROUP_SUMMARY)!=0) return false;
    if(s.isOngoing()) return false;
    if((n.flags&Notification.FLAG_FOREGROUND_SERVICE)!=0) return false;
    return true;
  }
  static StatusBarNotification[] act(){ NotifService i=inst; if(i==null) return new StatusBarNotification[0]; try{ StatusBarNotification[] a=i.getActiveNotifications(); return a==null?new StatusBarNotification[0]:a; }catch(Exception e){ return new StatusBarNotification[0]; } }
  /** {pkg:개수} */
  static String summary(){ JSONObject o=new JSONObject(); try{ for(StatusBarNotification s:act()){ if(!counts(s)) continue; String p=s.getPackageName(); o.put(p,o.optInt(p,0)+1); } }catch(Exception e){} return o.toString(); }
  static String cut(CharSequence c,int n){ if(c==null) return ""; String s=c.toString().replace('\n',' ').trim(); return s.length()>n?s.substring(0,n)+"…":s; }
  /** 한 앱의 최근 알림 (최신순, 최대 5개) */
  static String list(String pkg){ JSONArray a=new JSONArray(); try{ java.util.List<StatusBarNotification> L=new java.util.ArrayList<>();
      for(StatusBarNotification s:act()) if(pkg.equals(s.getPackageName())&&counts(s)) L.add(s);
      java.util.Collections.sort(L,(x,y)->Long.compare(y.getPostTime(),x.getPostTime()));
      for(int k=0;k<Math.min(5,L.size());k++){ StatusBarNotification s=L.get(k); android.os.Bundle e=s.getNotification().extras;
        CharSequence t=e.getCharSequence(Notification.EXTRA_TITLE), x=e.getCharSequence(Notification.EXTRA_BIG_TEXT); if(x==null) x=e.getCharSequence(Notification.EXTRA_TEXT);
        JSONObject o=new JSONObject(); o.put("key",s.getKey()); o.put("t",cut(t,40)); o.put("x",cut(x,90)); o.put("at",s.getPostTime()); a.put(o); }
    }catch(Exception e){} return a.toString(); }
  static StatusBarNotification byKey(String key){ for(StatusBarNotification s:act()) if(s.getKey().equals(key)) return s; return null; }

  /** v48 운전 모드: 문자·카카오톡 알림만 골라 읽기(저장·전송 없음). READ_SMS 없음. */
  static boolean isMsg(StatusBarNotification s){
    if(!counts(s)) return false;
    Notification n=s.getNotification();
    if(n!=null && Notification.CATEGORY_MESSAGE.equals(n.category)) return true;
    // v50: 문자 앱이라도 일정·오류·상태 알림(예: 뉴니버스 문자 「달력에 넣었어요」)은 문자가 아님
    if(n!=null && n.category!=null) return false;
    String p=s.getPackageName();
    return "kr.newniverse.sms".equals(p)||"com.samsung.android.messaging".equals(p)
      ||"com.android.mms".equals(p)||"com.google.android.apps.messaging".equals(p)
      ||"com.android.messaging".equals(p)||"com.kakao.talk".equals(p);
  }
  static String msgPeek(){
    JSONArray a=new JSONArray();
    try{
      java.util.List<StatusBarNotification> L=new java.util.ArrayList<>();
      for(StatusBarNotification s:act()) if(isMsg(s)) L.add(s);
      java.util.Collections.sort(L,(x,y)->Long.compare(y.getPostTime(),x.getPostTime()));
      java.util.Set<String> seen=new java.util.HashSet<>();
      for(int k=0;k<L.size()&&a.length()<8;k++){
        StatusBarNotification s=L.get(k);
        String[] w=DriveReader.extract(s.getNotification());   // v49: MessagingStyle 마지막 메시지까지
        String who=cut(w[0],40), text=DriveReader.readText(w[1]);   // v59: 화면 쪽(웹) 읽기도 같은 규칙(400자·이하 생략)
        if(who.isEmpty()&&text.isEmpty()) continue;
        String key=s.getKey(); if(!seen.add(key)) continue;
        JSONObject o=new JSONObject();
        o.put("key",key); o.put("pkg",s.getPackageName()); o.put("who",who); o.put("text",text); o.put("at",s.getPostTime());
        a.put(o);
      }
    }catch(Exception e){}
    return a.toString();
  }
}
