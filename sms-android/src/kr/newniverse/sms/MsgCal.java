package kr.newniverse.sms;

/**
 * v12: 대화방 말풍선 아래 일정 카드(순수 자바).
 * 받은 문자를 열 때마다 본문을 다시 읽어 카드를 그릴지 정함(받을 때 알림이 떠야만 하는 것이 아님).
 * v13: 자동 넣기를 꺼도 카드는 보여 줌. 달력 권한이 아직 없어도 카드는 뜨고, 넣기를 누르면 권한을 묻게 함. 자동으로 넣은 카드는 ‘넣었어요 · 취소’.
 */
final class MsgCal {
  static final class Card {
    String state="ask", title="", label="", loc="", org="";
    long when, endMs; boolean hasTime;
  }

  /**
   * show: 사용자가 설정에서 명시적으로 끄지 않았으면 true.
   * incoming: 받은 문자만(보낸 문자에는 카드를 안 그림).
   * dismissed: 이 문자에 ‘아니요’를 누름.
   * added: 이미 뉴니버스 달력에 있음.
   */
  static Card card(String body,long at,String contact,String addr,long now,boolean show,boolean incoming,boolean dismissed,boolean added){
    if(!show||!incoming||dismissed||body==null||body.trim().isEmpty()) return null;
    try{
      if(SmsSafety.isAd(body)||SmsSafety.suspicious(body)) return null;
      ApptParser.R r=ApptParser.parse(body,at,contact,addr);
      if(r==null||r.kind==ApptParser.CANCEL) return null;
      if(r.when<now-3600L*1000) return null;
      Card c=new Card();
      c.title=r.title==null||r.title.isEmpty()?"일정":r.title;
      c.label=Casual.askLine(r);
      c.loc=r.location==null?"":r.location;
      c.org=r.org==null?"":r.org;
      c.when=r.when; c.endMs=r.endMs; c.hasTime=r.hasTime;
      c.state=added?"added":"ask";
      return c;
    }catch(Throwable e){ return null; } // 한 통의 읽기 오류가 대화 전체를 막지 않게
  }

  /** 같은 시각·같은 제목(또는 보낸 곳)이면 이미 넣은 일정 */
  static boolean already(java.util.List<CalLogic.Entry> l,ApptParser.R r,String sender){
    if(l==null||r==null) return false;
    String org=r.org==null?"":r.org;
    for(CalLogic.Entry e:l){
      if(e==null||e.undone) continue;
      if(e.start==r.when&&((!org.isEmpty()&&org.equals(e.org))||(r.title!=null&&r.title.equals(e.title)))) return true;
      if(sender!=null&&!sender.isEmpty()&&CalLogic.find(l,sender,org,ApptParser.dayOf(r.when))!=null) return true;
    }
    return false;
  }

  /** v13: 자동 넣기를 꺼도 카드는 보여 줌(확정은 묻고, 친구 약속도 물음). 숨김은 문자마다 ‘아니요’. */
  static boolean showCards(boolean on,boolean asked){ return true; }

  static String addedLine(ApptParser.R r){
    if(r==null) return "달력에 넣었어요";
    String when=Casual.label(r.when,r.hasTime);
    String loc=r.location==null||r.location.isEmpty()?"":" · "+r.location;
    return when+loc;
  }
}
