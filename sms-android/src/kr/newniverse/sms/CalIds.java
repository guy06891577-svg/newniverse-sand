package kr.newniverse.sms;

import java.util.*;

/**
 * v13: 같은 문자(id)로 달력에 두 번 넣지 않기. 순수 자바(저장은 AutoCal 이 함).
 */
final class CalIds {
  static final int MAX=200;

  static boolean seen(Set<String> ids,String key){
    return key!=null&&!key.isEmpty()&&ids!=null&&ids.contains(key);
  }

  static void mark(Set<String> ids,String key){
    if(ids==null||key==null||key.isEmpty()) return;
    ids.add(key);
  }

  /** 앞에 넣은 것부터 최대 max 개만 남김 */
  static List<String> cap(Set<String> ids,int max){
    List<String> out=new ArrayList<>();
    if(ids==null) return out;
    int n=0; for(String k:ids){ if(k==null||k.isEmpty()) continue; out.add(k); if(++n>=max) break; }
    return out;
  }

  /** 같은 시각·같은 제목(또는 보낸 곳)이면 이미 있는 일정 */
  static boolean sameEvent(List<CalLogic.Entry> l,ApptParser.R r){
    return MsgCal.already(l,r,null);
  }
}
