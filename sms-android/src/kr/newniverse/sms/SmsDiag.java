package kr.newniverse.sms;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import org.json.JSONObject;
import org.json.JSONArray;

/**
 * v3: 설정 화면에 보여주는 짧은 저장 기록. 문자 본문·번호·비밀은 남기지 않음.
 * (시각, 저장 결과/예외 종류, 받은 편지함 개수, 기본 앱 여부, 권한, 런처의 마지막 조회)
 * v4: 장문·사진(MMS) — 마지막 도착 신호 시각, 내려받기 결과·오류 번호·HTTP 상태, 저장 여부, ‘받았어요’ 응답, 못 받은 장문 수
 */
final class SmsDiag {
  static final String PREF="nv_diag";

  static SharedPreferences p(Context c){ return c.getSharedPreferences(PREF,Context.MODE_PRIVATE); }

  static int inboxCount(Context c){
    if(!Nv.has(c,android.Manifest.permission.READ_SMS)) return -1;
    try(Cursor q=c.getContentResolver().query(Telephony.Sms.Inbox.CONTENT_URI,new String[]{"_id"},null,null,null)){
      return q==null?-1:q.getCount();
    }catch(Exception e){ return -1; }
  }

  static void snapshotPerms(SharedPreferences.Editor e,Context c){
    e.putBoolean("def",Nv.isDefault(c));
    e.putBoolean("read",Nv.has(c,android.Manifest.permission.READ_SMS));
    e.putBoolean("recv",Nv.has(c,android.Manifest.permission.RECEIVE_SMS));
    e.putBoolean("send",Nv.has(c,android.Manifest.permission.SEND_SMS));
    e.putInt("inbox",inboxCount(c));
  }

  /** 받은 문자 처리 결과. insert = ok|retry-ok|dup|fail|parse , err = 예외 클래스 이름만 */
  static void incoming(Context c,String source,String insert,String err){
    try{
      SharedPreferences.Editor e=p(c).edit();
      e.putLong("at",System.currentTimeMillis());
      e.putString("source",source==null?"":source);
      e.putString("insert",insert==null?"":insert);
      e.putString("err",err==null?"":err);
      snapshotPerms(e,c);
      e.apply();
    }catch(Exception x){}
  }

  /** 런처가 FeedProvider 를 호출했을 때. method/ok/rows/err 만 남김(본문 없음) */
  static void feed(Context c,String method,boolean ok,int rows,String err){
    try{
      SharedPreferences.Editor e=p(c).edit();
      e.putLong("feed_at",System.currentTimeMillis());
      e.putString("feed_method",method==null?"":method);
      e.putBoolean("feed_ok",ok);
      e.putInt("feed_rows",rows);
      e.putString("feed_err",err==null?"":err);
      e.apply();
    }catch(Exception x){}
  }

  /** v4: 장문 처리. at>0 이면 도착 신호 시각도 갱신. state = pending|retry|ok|dup|fail|parse|ignored */
  static void mms(Context c,long at,String state,int code,int http,boolean saved,String err,Object unused){
    try{
      SharedPreferences.Editor e=p(c).edit();
      if(at>0){ e.putLong("mms_at",at); e.putBoolean("mms_saved",false); e.putInt("mms_code",0); e.putInt("mms_http",0); e.putString("mms_err",""); e.putString("mms_ack",""); }
      e.putLong("mms_upd",System.currentTimeMillis());
      e.putString("mms_state",state==null?"":state);
      if(at<=0||code!=0) e.putInt("mms_code",code);
      if(http!=0) e.putInt("mms_http",http);
      if(saved) e.putBoolean("mms_saved",true);
      if(err!=null&&!err.isEmpty()) e.putString("mms_err",err);
      e.apply();
    }catch(Exception x){}
  }
  /** v5: 달력 등록 단계. steps = skip | try>ok | try>fail | ask | ask>ok | ask>no | ask>fail, reason = CalDecide 이유 코드 (본문·번호 없음) */
  static void cal(Context c,String steps,String reason){
    try{ p(c).edit().putLong("cal_at",System.currentTimeMillis()).putString("cal_steps",steps==null?"":steps).putString("cal_reason",reason==null?"":reason).putString("cal_ver",Nv.VER).apply(); }catch(Exception x){}
  }
  /** v7: 다시 읽기 진행 표시 — 각 단계에 들어가기 *전에* 남겨서, 멈추거나 죽어도 어느 단계였는지 남음. phase=start 면 요청 시각도 갱신 */
  static void rrPhase(Context c,String phase){
    try{ SharedPreferences.Editor e=p(c).edit(); if("start".equals(phase)) e.putLong("rr_start",System.currentTimeMillis()); e.putString("rr_phase",phase==null?"":phase).apply(); }catch(Exception x){}
  }
  /** v7: ‘마지막 문자 다시 읽기’ 기록. 문자 종류·시각·글자 수·확인한 개수·읽기 단계·결과만 (본문·번호 없음) */
  static void rr(Context c,String type,long msgAt,int len,int nSms,int nMms,String qerr,String stage,String steps,String reason,String lines,int rank){
    try{ p(c).edit().putLong("rr_at",System.currentTimeMillis()).putString("rr_type",type==null?"":type).putLong("rr_msg_at",msgAt).putInt("rr_len",len)
      .putInt("rr_sms",nSms).putInt("rr_mms",nMms).putString("rr_qerr",qerr==null?"":qerr).putString("rr_stage",stage==null?"":stage)
      .putString("rr_steps",steps==null?"":steps).putString("rr_reason",reason==null?"":reason).putString("rr_lines",lines==null?"[]":lines).putInt("rr_rank",rank).putString("rr_ver",Nv.VER).putString("rr_phase","done").apply(); }catch(Exception x){}
  }
  /** v8: 알림 상태(posted·perm·off·channel·notshown·error:…) — ‘성공’이라고 말하기 전에 알림이 정말 떴는지 */
  static void calNotif(Context c,String st){ try{ p(c).edit().putString("cal_notif",st==null?"":st).putLong("cal_notif_at",System.currentTimeMillis()).apply(); }catch(Throwable x){} }
  /** v8: 받는 순간의 자동 처리 기록(‘다시 읽기’ 기록 rr_* 와 따로). 본문·번호 없음 */
  static void autoPhase(Context c,String src,String phase){ try{ SharedPreferences.Editor e=p(c).edit(); if("enter".equals(phase)){ e.putLong("auto_enter",System.currentTimeMillis()); e.putString("auto_src",src==null?"":src); } e.putString("auto_phase",phase==null?"":phase).apply(); }catch(Throwable x){} }
  static void autoNoDate(Context c,String src){ try{ p(c).edit().putLong("auto_nd_at",System.currentTimeMillis()).putString("auto_nd_src",src==null?"":src).apply(); }catch(Throwable x){} }
  static void auto(Context c,String src,int len,String stage,String steps,String reason){
    try{ p(c).edit().putLong("auto_at",System.currentTimeMillis()).putString("auto_src",src==null?"":src).putInt("auto_len",len).putString("auto_stage",stage==null?"":stage)
      .putString("auto_steps",steps==null?"":steps).putString("auto_reason",reason==null?"":reason).putString("auto_phase","done").putString("auto_ver",Nv.VER).apply(); }catch(Throwable x){}
  }
  static void mmsParts(Context c,String sum){ try{ p(c).edit().putString("mms_parts",sum==null?"":sum).apply(); }catch(Exception x){} }
  /** v9: 장문(LMS) 보내기 기록. startAt>0 이면 새 보내기 시작(이전 결과 지움). 본문·번호 없음 */
  static void mmsOut(Context c,String stage,int len,int code,int http,int resp,String err,long startAt,boolean saved){
    try{ SharedPreferences.Editor e=p(c).edit();
      if(startAt>0){ e.putLong("mo_at",startAt).putInt("mo_n",p(c).getInt("mo_n",0)+1).remove("mo_done_at").remove("mo_ok").putInt("mo_code",0).putInt("mo_http",0).putInt("mo_resp",0).putString("mo_err","").putInt("mo_bytes",0).putBoolean("mo_saved",false); }
      e.putString("mo_stage",stage==null?"":stage).putInt("mo_len",len).putLong("mo_stage_at",System.currentTimeMillis());
      if(code!=0) e.putInt("mo_code",code); if(http!=0) e.putInt("mo_http",http); if(resp!=0) e.putInt("mo_resp",resp);
      if(err!=null&&!err.isEmpty()) e.putString("mo_err",err);
      if(!"build".equals(stage)) e.putBoolean("mo_saved",saved);
      e.apply(); }catch(Throwable x){}
  }
  static void mmsOutBytes(Context c,int n){ try{ p(c).edit().putInt("mo_bytes",n).apply(); }catch(Throwable x){} }
  static void mmsOutDone(Context c,boolean ok){ try{ p(c).edit().putLong("mo_done_at",System.currentTimeMillis()).putBoolean("mo_ok",ok).apply(); }catch(Throwable x){} }
  /** v15: 실패한 장문 말풍선에 보여 줄 원인(‘코드 8 · 모바일 데이터 연결 없음 · HTTP 200’). 마지막 장문 보내기와 시각이 맞을 때만. 본문·번호 없음 */
  static String outFailText(Context c,long msgDateMs){
    try{ SharedPreferences p=p(c); long at=p.getLong("mo_at",0); if(at==0||Math.abs(msgDateMs-at)>120000L) return "";
      if(p.getBoolean("mo_ok",false)) return "";
      boolean done=p.getLong("mo_done_at",0)>0, err="error".equals(p.getString("mo_stage",""));
      if(!done&&!err) return "";
      int code=p.getInt("mo_code",0), http=p.getInt("mo_http",0), resp=p.getInt("mo_resp",0);
      return MmsLogic.failText(code,http,resp); }catch(Throwable e){ return ""; }
  }
  /** v15: 받은 문자(SMS·장문) 알림 기록 — 런처 운전 모드는 이 알림을 보고 읽어 주므로, 알림이 떴는지가 곧 읽기 시작 조건. 본문·번호는 남기지 않음 */
  static void notifyRec(Context c,String src,String why,int len){
    try{ p(c).edit().putLong("mn_at",System.currentTimeMillis()).putString("mn_src",src==null?"":src).putString("mn_why",why==null?"":why).putInt("mn_len",len).putInt("mn_n",p(c).getInt("mn_n",0)+1).apply(); }catch(Throwable x){}
  }
  static String notifyWhyLabel(String w){
    switch(w==null?"":w){
      case "posted": return "알림을 띄움 (운전 모드면 읽어 줘요)";
      case "viewing": return "건너뜀 · 그 사람과의 대화 화면을 보는 중";
      case "dup": return "건너뜀 · 이미 알린 문자";
      case "blocked": return "알림 막힘 · 이 앱 알림이 꺼져 있어요";
      case "blocked-channel": return "알림 막힘 · ‘받은 문자’ 알림 종류가 꺼져 있어요";
      case "notshown": return "보냈지만 떠 있지 않음";
      case "nonm": return "알림 서비스 없음";
      case "err": return "알림을 띄우다 오류";
      case "": return "—";
      default: return w;
    }
  }
  static void mmsAck(Context c,String st){ try{ p(c).edit().putString("mms_ack",st==null?"":st).apply(); }catch(Exception x){} }

  static JSONObject json(Context c){
    JSONObject o=new JSONObject();
    try{
      SharedPreferences p=p(c);
      o.put("at",p.getLong("at",0));
      o.put("source",p.getString("source",""));
      o.put("insert",p.getString("insert",""));
      o.put("err",p.getString("err",""));
      o.put("inbox",inboxCount(c));
      o.put("def",Nv.isDefault(c));
      JSONObject pe=new JSONObject();
      pe.put("read",Nv.has(c,android.Manifest.permission.READ_SMS));
      pe.put("recv",Nv.has(c,android.Manifest.permission.RECEIVE_SMS));
      pe.put("send",Nv.has(c,android.Manifest.permission.SEND_SMS));
      o.put("perms",pe);
      o.put("feedAt",p.getLong("feed_at",0));
      o.put("feedMethod",p.getString("feed_method",""));
      o.put("feedOk",p.contains("feed_at")&&p.getBoolean("feed_ok",false));
      o.put("feedSeen",p.contains("feed_at")||p.getLong("feed_at",0)>0);
      o.put("feedRows",p.getInt("feed_rows",0));
      o.put("feedErr",p.getString("feed_err",""));
      String cs=p.getString("cal_steps",""), cr=p.getString("cal_reason","");
      o.put("calAt",p.getLong("cal_at",0)); o.put("calSteps",cs); o.put("calReason",cr);
      o.put("calLabel",cs.isEmpty()?"":AutoCal.labelOf(cs,cr)); o.put("calGood",CalDecide.isGood(cs));
      String cv=p.getString("cal_ver","");
      o.put("calVer",cv); o.put("calCurrent",cv.equals(Nv.VER)); // 이 버전이 남긴 기록인지(아니면 예전 버전 기록)
      String rs=p.getString("rr_steps",""), rr=p.getString("rr_reason","");
      o.put("rrAt",p.getLong("rr_at",0)); o.put("rrType",p.getString("rr_type","")); o.put("rrMsgAt",p.getLong("rr_msg_at",0)); o.put("rrLen",p.getInt("rr_len",0));
      o.put("rrSms",p.getInt("rr_sms",0)); o.put("rrMms",p.getInt("rr_mms",0)); o.put("rrQerr",p.getString("rr_qerr","")); o.put("rrStage",p.getString("rr_stage",""));
      o.put("rrRank",p.getInt("rr_rank",0)); try{ o.put("rrLines",new JSONArray(p.getString("rr_lines","[]"))); }catch(Exception x){ o.put("rrLines",new JSONArray()); }
      o.put("rrStart",p.getLong("rr_start",0)); o.put("rrPhase",p.getString("rr_phase",""));
      o.put("rrSteps",rs); o.put("rrReason",rr); o.put("rrLabel",rs.isEmpty()?"":AutoCal.labelOf(rs,rr)); o.put("rrGood",CalDecide.isGood(rs));
      String cn=p.getString("cal_notif",""); o.put("calNotif",cn); o.put("calNotifAt",p.getLong("cal_notif_at",0)); o.put("calNotifLabel",cn.isEmpty()?"":AutoCal.notifLabel(cn));
      String as=p.getString("auto_steps",""), ar=p.getString("auto_reason","");
      o.put("autoNdAt",p.getLong("auto_nd_at",0)); o.put("autoNdSrc",p.getString("auto_nd_src",""));
      o.put("autoAt",p.getLong("auto_at",0)); o.put("autoEnter",p.getLong("auto_enter",0)); o.put("autoSrc",p.getString("auto_src","")); o.put("autoLen",p.getInt("auto_len",0)); o.put("autoStage",p.getString("auto_stage",""));
      o.put("autoSteps",as); o.put("autoReason",ar); o.put("autoLabel",as.isEmpty()?"":AutoCal.labelOf(as,ar)); o.put("autoGood",CalDecide.isGood(as)); o.put("autoPhase",p.getString("auto_phase",""));
      o.put("notifOk",AutoCal.notifBlock(c,AutoCal.CH_ASK)); o.put("pendCount",new JSONArray(AutoCal.pendJson(c)).length());
      o.put("calOn",AutoCal.on(c)); o.put("calPerm",AutoCal.perm(c));
      o.put("mmsAt",p.getLong("mms_at",0));
      o.put("mmsUpd",p.getLong("mms_upd",0));
      o.put("mmsState",p.getString("mms_state",""));
      o.put("mmsCode",p.getInt("mms_code",0));
      o.put("mmsCodeLabel",p.getInt("mms_code",0)==0?"":MmsLogic.errLabel(p.getInt("mms_code",0)));
      o.put("mmsHttp",p.getInt("mms_http",0));
      o.put("mmsSaved",p.getBoolean("mms_saved",false));
      o.put("mmsErr",p.getString("mms_err",""));
      o.put("moAt",p.getLong("mo_at",0)); o.put("moN",p.getInt("mo_n",0)); o.put("moStage",p.getString("mo_stage","")); o.put("moStageLabel",MmsLogic.outStageLabel(p.getString("mo_stage","")));
      o.put("moStageAt",p.getLong("mo_stage_at",0)); o.put("moLen",p.getInt("mo_len",0)); o.put("moBytes",p.getInt("mo_bytes",0));
      int mc=p.getInt("mo_code",0), mr=p.getInt("mo_resp",0); o.put("moCode",mc); o.put("moCodeLabel",mc==0?"":MmsLogic.sendErrLabel(mc)); o.put("moHttp",p.getInt("mo_http",0));
      o.put("moResp",mr); o.put("moRespLabel",mr==0?"":MmsLogic.respLabel(mr)); o.put("moErr",p.getString("mo_err","")); o.put("moSaved",p.getBoolean("mo_saved",false));
      o.put("mnAt",p.getLong("mn_at",0)); o.put("mnSrc",p.getString("mn_src","")); o.put("mnWhy",p.getString("mn_why","")); o.put("mnWhyLabel",notifyWhyLabel(p.getString("mn_why",""))); o.put("mnLen",p.getInt("mn_len",0)); o.put("mnN",p.getInt("mn_n",0));
      o.put("moDoneAt",p.getLong("mo_done_at",0)); o.put("moOk",p.getBoolean("mo_ok",false));
      o.put("mmsAck",p.getString("mms_ack","")); o.put("mmsParts",p.getString("mms_parts",""));
      o.put("mmsPending",MmsInbox.pendingCount(c));
      o.put("ver",Nv.VER);
    }catch(Exception e){}
    return o;
  }

  @SuppressWarnings("unused")
  static Uri inboxUri(){ return Telephony.Sms.Inbox.CONTENT_URI; }
}
