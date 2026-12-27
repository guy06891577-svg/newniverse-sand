package kr.newniverse.phone;

import static org.junit.Assert.*;
import android.media.AudioManager;
import android.provider.Telephony;
import java.util.*;
import org.junit.*;

/** v13 순수 규칙 시험: 번호 맞추기 · 문자 고르기(인증번호·링크·짧은 대답·빈 문자·수발신 정렬) · 길이 자르기 · 읽기 문장 · 읽기 판단(무음·진동·대기 전화·설정) */
public class V13SmsBeforeTest {
  static final int IN=Telephony.Sms.MESSAGE_TYPE_INBOX, OUT=Telephony.Sms.MESSAGE_TYPE_SENT;
  static final TimeZone KST=TimeZone.getTimeZone("Asia/Seoul");
  static final long NOW;
  static { Calendar c=Calendar.getInstance(KST); c.clear(); c.set(2026,11,27,14,0); NOW=c.getTimeInMillis(); }
  static final long DAY=86400000L;
  static SmsBeforeCall.Msg m(String a,String b,long ago,int t){ return new SmsBeforeCall.Msg(a,b,NOW-ago,t); }

  @Test public void numberKeyMatchesKoreanFormats(){
    String k="01012345678";
    for(String n:new String[]{"010-1234-5678","01012345678","+821012345678","+82 10-1234-5678","82-10-1234-5678","821012345678","0082 10 1234 5678","010 1234 5678","+82 (0)10-1234-5678"})
      assertEquals(n,k,SmsBeforeCall.key(n));
    assertEquals("0541234567",SmsBeforeCall.key("054-123-4567"));
    assertEquals("0541234567",SmsBeforeCall.key("+82-54-123-4567"));
    assertEquals("0212345678",SmsBeforeCall.key("02-1234-5678"));
    assertEquals("0212345678",SmsBeforeCall.key("+82 2 1234 5678"));
    assertEquals("",SmsBeforeCall.key(""));
    assertEquals("",SmsBeforeCall.key(null));
    assertEquals("",SmsBeforeCall.key("KAKAOPAY"));
    assertNotEquals(k,SmsBeforeCall.key("01012345679"));
  }

  @Test public void pickMatchesAcrossFormatsAndBothDirections(){
    List<SmsBeforeCall.Msg> all=Arrays.asList(
      m("+82 10-1234-5678","하회탈 액자 두 개 주문할게요",3*DAY,IN),
      m("010-1234-5678","네 내일 보내 드릴게요",3*DAY-3600000L,OUT),
      m("01099998888","다른 사람 문자",DAY,IN),
      m("01012345678","임시 보관",DAY,Telephony.Sms.MESSAGE_TYPE_DRAFT));
    List<SmsBeforeCall.Msg> p=SmsBeforeCall.pick(all,"01012345678",2);
    assertEquals(2,p.size());
    assertEquals("네 내일 보내 드릴게요",p.get(0).body);   // 최신 먼저
    assertEquals(OUT,p.get(0).type);
    assertEquals("하회탈 액자 두 개 주문할게요",p.get(1).body);
  }

  @Test public void pickSkipsShortRepliesLinksAndOtpWhenMeaningfulExists(){
    List<SmsBeforeCall.Msg> all=Arrays.asList(
      m("01012345678","안동 하회탈 무드등 하나 사고 싶어요. 택배 되나요?",10*DAY,IN),
      m("01012345678","네 감사합니다",2*DAY,IN),
      m("01012345678","https://example.com/abc",DAY,IN),
      m("01012345678","[Web발신] 인증번호 123456",3600000L,IN));
    List<SmsBeforeCall.Msg> p=SmsBeforeCall.pick(all,"010-1234-5678",2);
    assertEquals(2,p.size());
    assertEquals("네 감사합니다",p.get(0).body);          // 뜻 있는 문자 1개 + 짧은 대답으로 채움
    assertEquals("안동 하회탈 무드등 하나 사고 싶어요. 택배 되나요?",p.get(1).body);
    for(SmsBeforeCall.Msg x:p) assertFalse(SmsBeforeCall.isOtp(x.body));
  }

  @Test public void pickFallsBackToLatestWhenOnlyWeakOnes(){
    List<SmsBeforeCall.Msg> only=Arrays.asList(m("01012345678","네",DAY,IN),m("01012345678","감사합니다",2*DAY,OUT));
    List<SmsBeforeCall.Msg> p=SmsBeforeCall.pick(only,"01012345678",2);
    assertEquals(2,p.size()); assertEquals("네",p.get(0).body);
    List<SmsBeforeCall.Msg> otp=Arrays.asList(m("01012345678","[Web발신] 인증번호 123456",DAY,IN));
    p=SmsBeforeCall.pick(otp,"01012345678",2);
    assertEquals(1,p.size());
    assertEquals("",SmsBeforeCall.speech(p,NOW,KST));   // 인증번호는 읽지 않음
  }

  @Test public void emptyAndOtherNumbersGiveNothing(){
    List<SmsBeforeCall.Msg> all=Arrays.asList(m("01012345678","   ",DAY,IN),m("01055556666","안녕하세요 주문 문의드려요",DAY,IN));
    assertTrue(SmsBeforeCall.pick(all,"01012345678",2).isEmpty());
    assertTrue(SmsBeforeCall.pick(all,"",2).isEmpty());
    assertTrue(SmsBeforeCall.pick(null,"01012345678",2).isEmpty());
  }

  @Test public void classifiers(){
    assertTrue(SmsBeforeCall.isOtp("[Web발신] 인증번호 123456"));
    assertTrue(SmsBeforeCall.isOtp("인증 코드: 4821 를 입력하세요"));
    assertFalse(SmsBeforeCall.isOtp("인증번호 알려 주세요"));
    assertTrue(SmsBeforeCall.isLinkOnly("https://naver.me/xyzabc"));
    assertTrue(SmsBeforeCall.isLinkOnly("www.example.kr/a?b=1"));
    assertFalse(SmsBeforeCall.isLinkOnly("사진 여기 있어요 https://naver.me/xyzabc 확인해 주세요"));
    assertTrue(SmsBeforeCall.isShortReply("네 감사합니다"));
    assertTrue(SmsBeforeCall.isShortReply("넵!"));
    assertTrue(SmsBeforeCall.isShortReply("ㅋㅋ"));
    assertFalse(SmsBeforeCall.isShortReply("네 내일 오후 3시에 매장으로 갈게요"));
    assertTrue(SmsBeforeCall.meaningful("하회탈 두 개 주문합니다"));
  }

  @Test public void clipKeepsShortAndCutsLongNaturally(){
    assertEquals("짧은 문자",SmsBeforeCall.clip("짧은\n문자",90));
    StringBuilder b=new StringBuilder(); for(int i=0;i<30;i++) b.append("안녕하세요 ");
    String c=SmsBeforeCall.clip(b.toString(),90);
    assertTrue(c.endsWith("…"));
    assertTrue(c.codePointCount(0,c.length())<=91);
    assertTrue(c.substring(0,c.length()-1).endsWith("안녕하세요"));
  }

  @Test public void speechTextIsNaturalAndDropsUrls(){
    List<SmsBeforeCall.Msg> p=SmsBeforeCall.pick(Arrays.asList(
      m("01012345678","하회탈 액자 주문합니다 사진 https://example.com/p/1 참고해 주세요",3*DAY,IN)),"01012345678",2);
    String s=SmsBeforeCall.speech(p,NOW,KST);
    assertTrue(s,s.startsWith("3일 전 받은 문자입니다. "));
    assertFalse(s,s.contains("http"));
    assertTrue(s,s.contains("링크"));
    List<SmsBeforeCall.Msg> sent=SmsBeforeCall.pick(Arrays.asList(m("01012345678","내일 오전에 보내 드릴게요",DAY,OUT)),"01012345678",2);
    assertEquals("어제 보낸 문자입니다. 내일 오전에 보내 드릴게요.",SmsBeforeCall.speech(sent,NOW,KST));
  }

  @Test public void speakRules(){
    int N=AudioManager.RINGER_MODE_NORMAL, S=AudioManager.RINGER_MODE_SILENT, V=AudioManager.RINGER_MODE_VIBRATE;
    assertEquals(SmsSpeakRules.Why.SPEAK,SmsSpeakRules.decide(true,true,false,false,false,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.OFF,SmsSpeakRules.decide(false,true,false,false,false,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.NOT_RINGING,SmsSpeakRules.decide(true,false,false,false,false,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.ALREADY,SmsSpeakRules.decide(true,true,true,false,false,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.WAITING,SmsSpeakRules.decide(true,true,false,true,false,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.QUIET_MODE,SmsSpeakRules.decide(true,true,false,false,true,N,false,"문자"));
    assertEquals(SmsSpeakRules.Why.SILENT,SmsSpeakRules.decide(true,true,false,false,false,S,false,"문자"));
    assertEquals(SmsSpeakRules.Why.SILENT,SmsSpeakRules.decide(true,true,false,false,false,V,false,"문자"));
    assertEquals(SmsSpeakRules.Why.SPEAK,SmsSpeakRules.decide(true,true,false,false,false,S,true,"문자"));
    assertEquals(SmsSpeakRules.Why.SPEAK,SmsSpeakRules.decide(true,true,false,false,false,V,true,"문자"));
    assertEquals(SmsSpeakRules.Why.WAITING,SmsSpeakRules.decide(true,true,false,true,false,S,true,"문자"));
    assertEquals(SmsSpeakRules.Why.NO_TEXT,SmsSpeakRules.decide(true,true,false,false,false,N,false,"  "));
    assertEquals(SmsSpeakRules.Why.NO_TEXT,SmsSpeakRules.decide(true,true,false,false,false,N,false,null));
    assertTrue(SmsSpeakRules.DELAY_MS>=500&&SmsSpeakRules.DELAY_MS<=1000);
  }
}
