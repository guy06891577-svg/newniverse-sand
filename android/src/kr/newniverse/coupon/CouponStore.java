package kr.newniverse.coupon;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 쿠폰 목록을 앱 안 파일(files/coupons.tsv)에 임시 파일 교체 방식으로 안전하게 저장해요.
 * 이미지 사본은 files/coupons/ 아래에 보관해 원본 사진이 지워져도 유지돼요.
 * 인터넷·외부 저장소 권한 없음.
 */
public final class CouponStore {
  public static final int TITLE_MAX = 60;
  public static final int CODE_MAX = 120;

  public static final class Coupon {
    public String id = "";
    public String title = "";
    public String expiry = "";        // YYYY-MM-DD 또는 ""
    public String barcode = "";
    public int barcodeFormat = 0;     // ML Kit Barcode.FORMAT_* 또는 0
    public String imageFile = "";     // files/coupons/ 안의 파일명
    public boolean used = false;
    public long createdAt = 0;
    public long usedAt = 0;

    public Coupon(){}
    public Coupon(String id, String title, String expiry, String barcode, int barcodeFormat, String imageFile, boolean used, long createdAt, long usedAt){
      this.id = id == null ? "" : id;
      this.title = clean(title, TITLE_MAX);
      this.expiry = cleanExpiry(expiry);
      this.barcode = clean(barcode, CODE_MAX);
      this.barcodeFormat = barcodeFormat;
      this.imageFile = cleanFile(imageFile);
      this.used = used;
      this.createdAt = createdAt;
      this.usedAt = usedAt;
    }
  }

  public final File file;
  public final File imgDir;
  final LinkedHashMap<String, Coupon> map = new LinkedHashMap<>();

  public CouponStore(File filesDir){
    this.file = new File(filesDir, "coupons.tsv");
    this.imgDir = new File(filesDir, "coupons");
    load();
  }

  public synchronized void load(){
    map.clear();
    if(!file.exists()) return;
    try(BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))){
      String line;
      while((line = r.readLine()) != null){
        if(line.isEmpty()) continue;
        String[] f = line.split("\t", -1);
        if(f.length < 9) continue;
        try{
          Coupon c = new Coupon(
              unesc(f[0]),
              unesc(f[1]),
              unesc(f[2]),
              unesc(f[3]),
              Integer.parseInt(f[4]),
              unesc(f[5]),
              "1".equals(f[6]),
              Long.parseLong(f[7]),
              Long.parseLong(f[8])
          );
          if(!c.id.isEmpty()) map.put(c.id, c);
        }catch(Exception e){}
      }
    }catch(IOException e){}
  }

  public synchronized boolean save(){
    File parent = file.getParentFile();
    if(parent != null && !parent.exists()) parent.mkdirs();
    File tmp = new File(file.getPath() + ".tmp");
    try(Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)){
      for(Coupon c : map.values()){
        w.write(esc(c.id) + "\t"
            + esc(clean(c.title, TITLE_MAX)) + "\t"
            + esc(cleanExpiry(c.expiry)) + "\t"
            + esc(clean(c.barcode, CODE_MAX)) + "\t"
            + c.barcodeFormat + "\t"
            + esc(cleanFile(c.imageFile)) + "\t"
            + (c.used ? "1" : "0") + "\t"
            + c.createdAt + "\t"
            + c.usedAt + "\n");
      }
    }catch(IOException e){
      tmp.delete();
      return false;
    }
    if(tmp.renameTo(file)) return true;
    // 일부 환경에서 대상 파일이 있으면 renameTo가 실패할 수 있어 보완
    if(file.exists() && file.delete() && tmp.renameTo(file)) return true;
    tmp.delete();
    return false;
  }

  public synchronized Coupon get(String id){
    if(id == null) return null;
    return map.get(id);
  }

  public synchronized boolean upsert(Coupon c){
    if(c == null) return false;
    if(c.id == null || c.id.isEmpty()) c.id = newId();
    c.title = clean(c.title, TITLE_MAX);
    if(c.title.isEmpty()) c.title = "쿠폰";
    c.expiry = cleanExpiry(c.expiry);
    c.barcode = clean(c.barcode, CODE_MAX);
    c.imageFile = cleanFile(c.imageFile);
    if(c.createdAt <= 0) c.createdAt = System.currentTimeMillis();
    map.put(c.id, c);
    return save();
  }

  public synchronized boolean setUsed(String id, boolean used, long nowMs){
    Coupon c = map.get(id);
    if(c == null) return false;
    c.used = used;
    c.usedAt = used ? nowMs : 0L;
    return save();
  }

  public synchronized boolean delete(String id){
    Coupon c = map.remove(id);
    if(c == null) return false;
    if(c.imageFile != null && !c.imageFile.isEmpty()){
      File img = imageFileOf(c);
      if(img != null && img.exists()) img.delete();
    }
    return save();
  }

  public File imageFileOf(Coupon c){
    if(c == null || c.imageFile == null || c.imageFile.isEmpty()) return null;
    String safe = cleanFile(c.imageFile);
    if(safe.isEmpty()) return null;
    return new File(imgDir, safe);
  }

  /**
   * 목록 정렬: 미사용 먼저(기한 임박순 → 기한 없는 쿠폰은 최신순), 사용 완료는 아래(최근 사용순).
   */
  public synchronized List<Coupon> list(){
    List<Coupon> out = new ArrayList<>(map.values());
    out.sort((a, b) -> {
      if(a.used != b.used) return a.used ? 1 : -1;
      if(a.used){
        return Long.compare(b.usedAt, a.usedAt);
      }
      boolean ae = !a.expiry.isEmpty(), be = !b.expiry.isEmpty();
      if(ae != be) return ae ? -1 : 1;
      if(ae){
        int cmp = a.expiry.compareTo(b.expiry);
        if(cmp != 0) return cmp;
      }
      return Long.compare(b.createdAt, a.createdAt);
    });
    return out;
  }

  /** 홈 카드용: 미사용 + 만료까지 0~7일 남은 쿠폰. 0~1일=우선순위 1.9, 2~7일=2.4 */
  public static final class HomeCard {
    public final Coupon coupon;
    public final int daysLeft;
    public final double priority;
    public HomeCard(Coupon coupon, int daysLeft, double priority){
      this.coupon = coupon; this.daysLeft = daysLeft; this.priority = priority;
    }
  }

  public synchronized List<HomeCard> upcomingForHome(long nowMs){
    List<HomeCard> out = new ArrayList<>();
    for(Coupon c : list()){
      if(c.used || c.expiry.isEmpty()) continue;
      Integer d = CouponParser.daysLeft(c.expiry, nowMs);
      if(d == null || d < 0 || d > 7) continue;
      double p = d <= 1 ? 1.9 : 2.4;
      out.add(new HomeCard(c, d, p));
    }
    out.sort((a, b) -> Double.compare(a.priority, b.priority) != 0
        ? Double.compare(a.priority, b.priority)
        : Integer.compare(a.daysLeft, b.daysLeft));
    return out;
  }

  public synchronized String homeCardsJson(long nowMs){
    List<HomeCard> cards = upcomingForHome(nowMs);
    StringBuilder sb = new StringBuilder("[");
    for(int i = 0; i < cards.size(); i++){
      HomeCard h = cards.get(i);
      if(i > 0) sb.append(',');
      String sub = (h.daysLeft == 0 ? "오늘 만료" : h.daysLeft == 1 ? "내일 만료" : h.daysLeft + "일 남음")
          + " · " + CouponParser.formatDisplayDate(h.coupon.expiry) + " · 눌러서 바코드 열기";
      sb.append('{')
        .append("\"id\":").append(q(h.coupon.id)).append(',')
        .append("\"title\":").append(q(h.coupon.title)).append(',')
        .append("\"expiry\":").append(q(h.coupon.expiry)).append(',')
        .append("\"daysLeft\":").append(h.daysLeft).append(',')
        .append("\"p\":").append(h.priority).append(',')
        .append("\"sub\":").append(q(sub))
        .append('}');
    }
    return sb.append(']').toString();
  }

  public static String newId(){
    return "c_" + System.currentTimeMillis() + "_" + Integer.toHexString((int)(Math.random() * 0xFFFF));
  }

  static String clean(String s, int max){
    if(s == null) return "";
    String t = s.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim().replaceAll(" {2,}", " ");
    if(t.codePointCount(0, t.length()) > max) t = t.substring(0, t.offsetByCodePoints(0, max));
    return t;
  }

  static String cleanExpiry(String s){
    if(s == null) return "";
    s = s.trim();
    if(s.length() == 10 && s.charAt(4) == '-' && s.charAt(7) == '-'){
      try{
        int y = Integer.parseInt(s.substring(0, 4));
        int m = Integer.parseInt(s.substring(5, 7));
        int d = Integer.parseInt(s.substring(8, 10));
        if(CouponParser.validDate(y, m, d)) return s;
      }catch(Exception e){}
    }
    return "";
  }

  static String cleanFile(String s){
    if(s == null) return "";
    String t = s.trim();
    if(t.contains("/") || t.contains("\\") || t.contains("..")) return "";
    return t;
  }

  static String esc(String s){
    if(s == null) return "";
    return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
  }

  static String unesc(String s){
    if(s == null) return "";
    StringBuilder b = new StringBuilder();
    for(int i = 0; i < s.length(); i++){
      char c = s.charAt(i);
      if(c == '\\' && i + 1 < s.length()){
        char d = s.charAt(++i);
        b.append(d == 't' ? '\t' : d == 'n' ? '\n' : d);
      }else b.append(c);
    }
    return b.toString();
  }

  static String q(String s){
    if(s == null) return "\"\"";
    StringBuilder b = new StringBuilder("\"");
    for(int i = 0; i < s.length(); i++){
      char c = s.charAt(i);
      if(c == '\\' || c == '"') b.append('\\').append(c);
      else if(c == '\n') b.append("\\n");
      else if(c == '\r') b.append("\\r");
      else if(c < 0x20) b.append(' ');
      else b.append(c);
    }
    return b.append('"').toString();
  }
}
