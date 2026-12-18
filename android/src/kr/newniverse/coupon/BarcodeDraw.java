package kr.newniverse.coupon;

/**
 * 1D 바코드(CODE_128, EAN_13, EAN_8, CODE_39, ITF) 모듈 패턴 생성기 (순수 자바).
 * 매장 화면에서 깔끔하고 선명한 바코드를 크게 그릴 때 쓰고, 지원하지 않는 형식(QR/DataMatrix 등)이면 null을 돌려 원본 사진을 보여 줘요.
 */
public final class BarcodeDraw {
  private BarcodeDraw(){}

  // ML Kit Barcode.FORMAT_* 상수 값 (Android 의존성 없이 순수 자바로 유지)
  public static final int FORMAT_CODE_128 = 1;
  public static final int FORMAT_CODE_39  = 2;
  public static final int FORMAT_EAN_13   = 32;
  public static final int FORMAT_EAN_8    = 64;
  public static final int FORMAT_ITF      = 128;
  public static final int FORMAT_QR_CODE  = 256;
  public static final int FORMAT_DATA_MATRIX = 16;

  /** 바코드 번호를 4자리씩 띄워 읽기 쉽게 꾸며요 */
  public static String formatDigits(String raw){
    if(raw == null) return "";
    String s = raw.trim();
    if(s.matches("[0-9]{8,24}")){
      StringBuilder b = new StringBuilder();
      for(int i = 0; i < s.length(); i++){
        if(i > 0 && i % 4 == 0) b.append(' ');
        b.append(s.charAt(i));
      }
      return b.toString();
    }
    return s;
  }

  /**
   * 1D 바코드 모듈 배열(true=검은 막대, false=흰 공백, 양쪽 여백 포함)을 만들어요.
   * 그릴 수 없는 형식·값이면 null.
   */
  public static boolean[] encode1D(String text, int format){
    if(text == null || text.isEmpty()) return null;
    switch(format){
      case FORMAT_CODE_128: return encodeCode128(text);
      case FORMAT_EAN_13:   return encodeEan13(text);
      case FORMAT_EAN_8:    return encodeEan8(text);
      case FORMAT_CODE_39:  return encodeCode39(text);
      case FORMAT_ITF:      return encodeItf(text);
      default: return null;
    }
  }

  // ---------- CODE 128 (Code C / Code B 자동 선택) ----------
  static final String[] C128 = {
    "212222","222122","222221","121223","121322","131222","122213","122312","132212","221213",
    "221312","231212","112232","122132","122231","113222","123122","123221","223211","221132",
    "221231","213212","223112","312131","311222","321122","321221","312212","322112","322211",
    "212123","212321","232121","111323","131123","131321","112313","132113","132311","211313",
    "231113","231311","112133","112331","132131","113123","113321","133121","313121","211331",
    "231131","213113","213311","213131","311123","311321","331121","312113","312311","332111",
    "314111","221411","431111","111224","111422","121124","121421","141122","141221","112214",
    "112412","122114","122411","142112","142211","241211","221114","413111","241112","134111",
    "111242","121142","121241","114212","124112","124211","411212","421112","421211","212141",
    "214121","412121","111143","111341","131141","114113","114311","411113","411311","113141",
    "114131","311141","411131","211412","211214","211232","2331112"
  };

  static boolean[] encodeCode128(String s){
    for(int i = 0; i < s.length(); i++){
      char c = s.charAt(i);
      if(c < 32 || c > 126) return null;
    }
    // 짝수 길이 순수 숫자(4자리 이상)면 Code C로 짧고 선명하게, 아니면 Code B
    boolean allDigits = s.length() >= 4 && s.length() % 2 == 0 && s.matches("[0-9]+");
    int[] codes;
    if(allDigits){
      int n = s.length() / 2;
      codes = new int[n + 3];
      codes[0] = 105; // Start C
      for(int i = 0; i < n; i++) codes[i + 1] = Integer.parseInt(s.substring(i * 2, i * 2 + 2));
      codes[n + 1] = checksum128(codes, n + 1);
      codes[n + 2] = 106; // Stop
    }else{
      int n = s.length();
      codes = new int[n + 3];
      codes[0] = 104; // Start B
      for(int i = 0; i < n; i++) codes[i + 1] = s.charAt(i) - 32;
      codes[n + 1] = checksum128(codes, n + 1);
      codes[n + 2] = 106; // Stop
    }
    return widthsToBits(codes, C128, 10);
  }

  static int checksum128(int[] codes, int len){
    int sum = codes[0];
    for(int i = 1; i < len; i++) sum += codes[i] * i;
    return sum % 103;
  }

  static boolean[] widthsToBits(int[] codes, String[] table, int quiet){
    int total = quiet * 2;
    for(int c : codes){
      String w = table[c];
      for(int i = 0; i < w.length(); i++) total += (w.charAt(i) - '0');
    }
    boolean[] bits = new boolean[total];
    int pos = quiet;
    for(int c : codes){
      String w = table[c];
      boolean bar = true;
      for(int i = 0; i < w.length(); i++){
        int cnt = w.charAt(i) - '0';
        for(int k = 0; k < cnt; k++) bits[pos++] = bar;
        bar = !bar;
      }
    }
    return bits;
  }

  // ---------- EAN-13 / EAN-8 ----------
  static final String[] EAN_L = {"0001101","0011001","0010011","0111101","0100011","0110001","0101111","0111011","0110111","0001011"};
  static final String[] EAN_G = {"0100111","0110011","0011011","0100001","0011101","0111001","0000101","0010001","0001001","0010111"};
  static final String[] EAN_R = {"1110010","1100110","1101100","1000010","1011100","1001110","1010000","1000100","1001000","1110100"};
  static final String[] EAN13_PARITY = {"LLLLLL","LLGLGG","LLGGLG","LLGGGL","LGLLGG","LGGLLG","LGGGLL","LGLGLG","LGLGGL","LGGLGL"};

  static boolean[] encodeEan13(String s){
    if(!s.matches("[0-9]{13}")) return null;
    int sum = 0;
    for(int i = 0; i < 12; i++) sum += (s.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
    if((10 - (sum % 10)) % 10 != (s.charAt(12) - '0')) return null;
    StringBuilder b = new StringBuilder();
    b.append("0000000000101");
    String par = EAN13_PARITY[s.charAt(0) - '0'];
    for(int i = 1; i <= 6; i++){
      int d = s.charAt(i) - '0';
      b.append(par.charAt(i - 1) == 'L' ? EAN_L[d] : EAN_G[d]);
    }
    b.append("01010");
    for(int i = 7; i <= 12; i++) b.append(EAN_R[s.charAt(i) - '0']);
    b.append("1010000000000");
    return strToBits(b);
  }

  static boolean[] encodeEan8(String s){
    if(!s.matches("[0-9]{8}")) return null;
    int sum = 0;
    for(int i = 0; i < 7; i++) sum += (s.charAt(i) - '0') * (i % 2 == 0 ? 3 : 1);
    if((10 - (sum % 10)) % 10 != (s.charAt(7) - '0')) return null;
    StringBuilder b = new StringBuilder();
    b.append("0000000101");
    for(int i = 0; i < 4; i++) b.append(EAN_L[s.charAt(i) - '0']);
    b.append("01010");
    for(int i = 4; i < 8; i++) b.append(EAN_R[s.charAt(i) - '0']);
    b.append("1010000000");
    return strToBits(b);
  }

  // ---------- CODE 39 ----------
  static final String C39_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%*";
  static final String[] C39_PAT = {
    "nnnwwnwnn","wnnwnnnnw","nnwwnnnnw","wnwwnnnnn","nnnwwnnnw","wnnwwnnnn","nnwwwnnnn","nnnwnnwnw","wnnwnnwnn","nnwwnnwnn",
    "wnnnnwnnw","nnwnnwnnw","wnwnnwnnn","nnnnwwnnw","wnnnwwnnn","nnwnwwnnn","nnnnnwwnw","wnnnnwwnn","nnwnnwwnn","nnnnwwwnn",
    "wnnnnnnww","nnwnnnnww","wnwnnnnwn","nnnnwnnww","wnnnwnnwn","nnwnwnnwn","nnnnnnwww","wnnnnnwwn","nnwnnnwwn","nnnnwnwwn",
    "wwnnnnnnw","nwwnnnnnw","wwwnnnnnn","nwnnwnnnw","wwnnwnnnn","nwwnwnnnn","nwnnnnwnw","wwnnnnwnn","nwwnnnwnn","nwnwnwnnn",
    "nwnwnnnwn","nwnnnwnwn","nnnwnwnwn","nwnnwnwnn"
  };

  static boolean[] encodeCode39(String raw){
    String s = raw.toUpperCase(java.util.Locale.ROOT);
    if(s.startsWith("*") && s.endsWith("*") && s.length() >= 2) s = s.substring(1, s.length() - 1);
    String full = "*" + s + "*";
    StringBuilder b = new StringBuilder("0000000000");
    for(int i = 0; i < full.length(); i++){
      int idx = C39_CHARS.indexOf(full.charAt(i));
      if(idx < 0) return null;
      String pat = C39_PAT[idx];
      for(int j = 0; j < 9; j++){
        char bit = (j % 2 == 0) ? '1' : '0';
        int w = pat.charAt(j) == 'w' ? 3 : 1;
        for(int k = 0; k < w; k++) b.append(bit);
      }
      b.append('0'); // inter-character narrow space
    }
    b.append("000000000");
    return strToBits(b);
  }

  // ---------- ITF (Interleaved 2 of 5) ----------
  static final String[] ITF_PAT = {
    "nnwwn","wnnnw","nwnnw","wwnnn","nnwnw","wnwnn","nwwnn","nnnww","wnnwn","nwnwn"
  };

  static boolean[] encodeItf(String s){
    if(s.length() < 2 || s.length() % 2 != 0 || !s.matches("[0-9]+")) return null;
    StringBuilder b = new StringBuilder("00000000001010");
    for(int i = 0; i < s.length(); i += 2){
      String p1 = ITF_PAT[s.charAt(i) - '0'];
      String p2 = ITF_PAT[s.charAt(i + 1) - '0'];
      for(int j = 0; j < 5; j++){
        int w1 = p1.charAt(j) == 'w' ? 3 : 1;
        int w2 = p2.charAt(j) == 'w' ? 3 : 1;
        for(int k = 0; k < w1; k++) b.append('1');
        for(int k = 0; k < w2; k++) b.append('0');
      }
    }
    b.append("111010000000000");
    return strToBits(b);
  }

  static boolean[] strToBits(StringBuilder b){
    boolean[] bits = new boolean[b.length()];
    for(int i = 0; i < b.length(); i++) bits[i] = b.charAt(i) == '1';
    return bits;
  }
}
