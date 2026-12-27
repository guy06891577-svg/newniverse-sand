package kr.newniverse.phone;

import android.Manifest;
import android.content.*;
import android.database.Cursor;
import android.provider.Telephony;
import org.json.*;
import java.util.*;
import java.util.regex.*;

/**
 * v13 「전화 올 때 예전 문자」: 걸려온 번호와 주고받은(받은·보낸) 최근 문자를 찾아 화면 표시용·읽어 주기용으로 정리해요.
 * 번호 맞추기는 통화 메모·상황 모드와 같은 ModeRules.key 를 써요(010-1234-5678 · +82 10… · 82-10… 모두 같은 번호).
 * 문자 내용은 폰 안에서만 읽고, 어디에도 저장하거나 보내지 않아요.
 */
final class SmsBeforeCall {
  private SmsBeforeCall(){}
  static final String PREF="nvp_smsread";
  static final int SCREEN_MAX=90, SPEAK_MAX=90, SCAN_MAX=4000;
  static final long SCAN_DAYS=730;

  static boolean on(Context c){ return c.getSharedPreferences(PREF,0).getBoolean("on",true); }
  static void setOn(Context c,boolean b){ c.getSharedPreferences(PREF,0).edit().putBoolean("on",b).apply(); }

  static final class Msg { String addr, body; long date; int type; Msg(String a,String b,long d,int t){ addr=a; body=b; date=d; type=t; } }

  /** 번호 열쇠. 「0082 10…」처럼 국제 전화 앞자리 00 이 붙은 것도 +82 로 보고 맞춰요. */
  static String key(String raw){
    if(raw==null) return "";
    String s=raw.trim();
    if(s.startsWith("00")) s="+"+s.substring(2);
    return ModeRules.key(s);
  }

  static final Pattern URL=Pattern.compile("(?i)((https?://|www\\.)\\S+|\\b[a-z0-9][a-z0-9-]*\\.(com|net|org|kr|io|me|co|ly|gl|link|app)(/\\S*)?)");
  static final Pattern OTP_WORD=Pattern.compile("인증\\s*(번호|코드)|본인\\s*확인\\s*(번호|코드)|승인\\s*번호|확인\\s*코드|일회용\\s*(비밀)?번호|verification\\s*code|\\bOTP\\b|\\bcode\\s*[:：]",Pattern.CASE_INSENSITIVE);
  static final Pattern CODE=Pattern.compile("(?<![0-9])[0-9]{4,8}(?![0-9])");
  static final Set<String> SHORT=new HashSet<>(Arrays.asList("네","넵","넹","예","응","ㅇㅇ","ㅇㅋ","ok","okay","yes","no","아니","아니요","감사","감사합니다","감사해요","고맙습니다","고마워요","ㄱㅅ","알겠습니다","알겠어요","확인","확인했습니다","확인했어요","좋아요","좋습니다","수고하세요","수고하셨습니다","수고했어요","안녕하세요"));

  static String flat(String s){ return s==null?"":s.replaceAll("\\s+"," ").trim(); }

  /** 인증번호 문자인지 (인증 낱말 + 숫자 코드) */
  static boolean isOtp(String body){
    String s=flat(body);
    return OTP_WORD.matcher(s).find()&&CODE.matcher(s).find();
  }
  /** 링크만 있는 문자인지 */
  static boolean isLinkOnly(String body){
    String s=flat(body); if(s.isEmpty()||!URL.matcher(s).find()) return false;
    String rest=URL.matcher(s).replaceAll("").replaceAll("[\\p{Punct}\\s]","");
    return rest.codePointCount(0,rest.length())<4;
  }
  /** 「네 감사합니다」처럼 짧고 뜻이 적은 대답인지 */
  static boolean isShortReply(String body){
    String s=flat(body).replaceAll("[\\p{Punct}\\s~ㅋㅎㅠㅜ]","").toLowerCase(Locale.ROOT);
    if(s.isEmpty()) return true;
    if(SHORT.contains(s)) return true;
    if(s.codePointCount(0,s.length())<=8){
      String t=s;
      for(String w:new String[]{"감사합니다","감사해요","고맙습니다","고마워요","알겠습니다","확인했습니다","수고하세요"}) t=t.replace(w,"");
      t=t.replace("네","").replace("넵","").replace("예","");
      return t.isEmpty();
    }
    return false;
  }
  static boolean meaningful(String body){ String s=flat(body); return !s.isEmpty()&&!isOtp(s)&&!isLinkOnly(s)&&!isShortReply(s); }

  /** 화면용: 한 줄로, 길면 자연스러운 자리(띄어쓰기·문장부호)에서 자르고 … */
  static String clip(String body,int max){
    String s=flat(body);
    if(s.codePointCount(0,s.length())<=max) return s;
    int end=s.offsetByCodePoints(0,max);
    String cut=s.substring(0,end);
    int sp=Math.max(cut.lastIndexOf(' '),Math.max(cut.lastIndexOf('.'),Math.max(cut.lastIndexOf(','),cut.lastIndexOf('!'))));
    if(sp>=max*6/10) cut=cut.substring(0,sp+(cut.charAt(sp)=='.'||cut.charAt(sp)=='!'?1:0));
    return cut.trim().replaceAll("[,]$","")+"…";
  }
  /** 읽기용: 주소(URL)는 「링크」로 바꾸고, 읽기 어려운 기호는 정리 */
  static String speakBody(String body){
    String s=flat(body);
    s=URL.matcher(s).replaceAll("링크");
    s=s.replaceAll("[\\[\\]<>{}|*_#^=~]+"," ").replaceAll("\\s+"," ").trim();
    return clip(s,SPEAK_MAX);
  }

  /** 이 번호와 주고받은 문자 중 보여 줄 것 고르기 (최신 먼저). 뜻 있는 문자를 먼저, 모자라면 짧은 대답·링크 문자로 채우고, 그래도 없으면 인증번호라도 */
  static List<Msg> pick(List<Msg> all,String num,int max){
    List<Msg> out=new ArrayList<>(); String k=key(num); if(k.isEmpty()||all==null) return out;
    List<Msg> mine=new ArrayList<>();
    for(Msg m:all){ if(m==null||flat(m.body).isEmpty()) continue; if(m.type!=Telephony.Sms.MESSAGE_TYPE_INBOX&&m.type!=Telephony.Sms.MESSAGE_TYPE_SENT) continue; if(k.equals(key(m.addr))) mine.add(m); }
    mine.sort((a,b)->Long.compare(b.date,a.date));
    for(Msg m:mine){ if(out.size()>=max) break; if(meaningful(m.body)) out.add(m); }
    // 채울 때는 짧은 대답을 링크만 있는 문자보다 먼저 (링크만 있는 문자는 누구인지 알려 주지 못함)
    for(Msg m:mine){ if(out.size()>=max) break; if(!out.contains(m)&&!isOtp(m.body)&&!isLinkOnly(m.body)) out.add(m); }
    for(Msg m:mine){ if(out.size()>=max) break; if(!out.contains(m)&&!isOtp(m.body)) out.add(m); }
    if(out.isEmpty()&&!mine.isEmpty()) out.add(mine.get(0));
    out.sort((a,b)->Long.compare(b.date,a.date));
    return out;
  }

  static String dirWord(int type){ return type==Telephony.Sms.MESSAGE_TYPE_SENT?"보낸 문자":"받은 문자"; }

  /** 읽어 줄 문장. 인증번호 문자는 소리 내어 읽지 않아요(빈 글). */
  static String speech(List<Msg> picked,long now,TimeZone tz){
    if(picked==null) return "";
    StringBuilder b=new StringBuilder();
    for(Msg m:picked){
      if(isOtp(m.body)) continue;
      String body=speakBody(m.body); if(body.isEmpty()) continue;
      String ago=MemoRules.ago(now,m.date,tz);
      if(b.length()>0) b.append(" 그리고 ");
      b.append(ago.isEmpty()?"":ago+" ").append(dirWord(m.type)).append("입니다. ").append(body);
      if(!body.endsWith(".")&&!body.endsWith("…")&&!body.endsWith("!")&&!body.endsWith("?")) b.append(".");
      if(b.length()>220) break;
    }
    return b.toString();
  }

  /** 문자 저장소에서 최근 문자(받은·보낸)를 읽어요. 허용이 없거나 실패하면 빈 목록 */
  static List<Msg> load(Context c){
    List<Msg> l=new ArrayList<>();
    if(!Nv.has(c,Manifest.permission.READ_SMS)) return l;
    long since=System.currentTimeMillis()-SCAN_DAYS*86400000L;
    String[] pr={Telephony.Sms.ADDRESS,Telephony.Sms.BODY,Telephony.Sms.DATE,Telephony.Sms.TYPE};
    String sel=Telephony.Sms.TYPE+" IN (?,?) AND "+Telephony.Sms.DATE+">=?";
    String[] args={String.valueOf(Telephony.Sms.MESSAGE_TYPE_INBOX),String.valueOf(Telephony.Sms.MESSAGE_TYPE_SENT),String.valueOf(since)};
    try(Cursor q=c.getContentResolver().query(Telephony.Sms.CONTENT_URI,pr,sel,args,Telephony.Sms.DATE+" DESC")){
      while(q!=null&&q.moveToNext()&&l.size()<SCAN_MAX) l.add(new Msg(q.getString(0),q.getString(1),q.getLong(2),q.getInt(3)));
    }catch(Throwable e){}
    return l;
  }

  static JSONObject result(Context c,List<Msg> all,String num,String pres){
    JSONObject o=new JSONObject();
    try{
      o.put("on",on(c)); o.put("items",new JSONArray()); o.put("speech","");
      if(!on(c)) return o;
      if(num==null||num.trim().isEmpty()||"hidden".equals(pres)||key(num).isEmpty()) return o;
      if(!Nv.has(c,Manifest.permission.READ_SMS)){ o.put("needSms",true); return o; }
      List<Msg> p=pick(all,num,2); long now=System.currentTimeMillis(); TimeZone tz=TimeZone.getDefault();
      JSONArray a=new JSONArray();
      for(Msg m:p){ JSONObject j=new JSONObject(); j.put("dir",m.type==Telephony.Sms.MESSAGE_TYPE_SENT?"sent":"in"); j.put("ago",MemoRules.ago(now,m.date,tz));
        j.put("text",clip(m.body,SCREEN_MAX)); j.put("otp",isOtp(m.body)); j.put("at",m.date); a.put(j); }
      o.put("items",a); o.put("speech",speech(p,now,tz));
    }catch(Throwable e){}
    return o;
  }
  static JSONObject forNumber(Context c,String num,String pres){ return result(c,load(c),num,pres); }
}
