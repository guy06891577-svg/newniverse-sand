package kr.newniverse.phone;

import android.media.AudioManager;

/** v13 읽어 주기 판단 규칙 (안드로이드 소리 부품 없이 시험하기 쉬운 순수 규칙) */
final class SmsSpeakRules {
  private SmsSpeakRules(){}
  static final long DELAY_MS=700;

  enum Why { SPEAK, OFF, NOT_RINGING, ALREADY, WAITING, QUIET_MODE, SILENT, NO_TEXT }

  /**
   * 읽을지 정해요.
   * ringing: 이 전화가 지금 울리는 중, otherBusy: 다른 통화가 진행 중(통화 중 걸려온 두 번째 전화),
   * quiet: 상황 모드가 이 번호를 조용히 처리, headset: 블루투스·유선 이어폰 연결.
   * 무음·진동이면 소리를 내지 않아요. 다만 이어폰이 꽂혀 있으면 이어폰으로만 들리니 읽어 줘요.
   */
  static Why decide(boolean on,boolean ringing,boolean already,boolean otherBusy,boolean quiet,int ringerMode,boolean headset,String speech){
    if(!on) return Why.OFF;
    if(!ringing) return Why.NOT_RINGING;
    if(already) return Why.ALREADY;
    if(otherBusy) return Why.WAITING;
    if(quiet) return Why.QUIET_MODE;
    if((ringerMode==AudioManager.RINGER_MODE_SILENT||ringerMode==AudioManager.RINGER_MODE_VIBRATE)&&!headset) return Why.SILENT;
    if(speech==null||speech.trim().isEmpty()) return Why.NO_TEXT;
    return Why.SPEAK;
  }
}
