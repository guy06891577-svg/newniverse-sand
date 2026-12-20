package kr.newniverse.sched;

import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * v63 모바일 청첩장·안내문 링크 안전 읽기.
 * - http / https 만 허용
 * - 사설 IP / 루프백 / 링크로컬 / 멀티캐스트 / CGNAT 차단 (리다이렉트 매 홉 재검사)
 * - 최대 3회 리다이렉트, 연결 5초 / 읽기 6초, 최대 512KB 제한
 */
public final class SchedUrlFetch {
  private SchedUrlFetch(){}

  public static final int MAX_BYTES = 512 * 1024;
  public static final int MAX_REDIRECTS = 3;
  public static final int CONNECT_TIMEOUT_MS = 5000;
  public static final int READ_TIMEOUT_MS = 6000;

  public static final class Result {
    public boolean ok;
    public String finalUrl = "";
    public String html = "";
    public String err = "";
  }

  public static boolean isSafeUrl(String rawUrl){
    if(rawUrl == null || rawUrl.trim().isEmpty()) return false;
    try {
      URL u = new URL(rawUrl.trim());
      String scheme = u.getProtocol();
      if(!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return false;
      String host = u.getHost();
      if(host == null || host.isEmpty()) return false;
      String hl = host.toLowerCase(Locale.US);
      if(hl.equals("localhost") || hl.endsWith(".local") || hl.endsWith(".internal")) return false;
      return true;
    } catch(Exception e){
      return false;
    }
  }

  public static boolean isPublicAddress(InetAddress addr){
    if(addr == null) return false;
    if(addr.isAnyLocalAddress() || addr.isLoopbackAddress()
        || addr.isLinkLocalAddress() || addr.isSiteLocalAddress()
        || addr.isMulticastAddress()) return false;
    byte[] b = addr.getAddress();
    if(b == null) return false;
    if(b.length == 4){
      int b0 = b[0] & 0xFF;
      int b1 = b[1] & 0xFF;
      if(b0 == 0 || b0 == 10 || b0 == 127) return false;
      if(b0 == 100 && b1 >= 64 && b1 <= 127) return false; // CGNAT 100.64.0.0/10
      if(b0 == 169 && b1 == 254) return false;             // link-local
      if(b0 == 172 && b1 >= 16 && b1 <= 31) return false;  // RFC1918
      if(b0 == 192 && b1 == 168) return false;             // RFC1918
      if(b0 >= 224) return false;                          // multicast/reserved
    } else if(b.length == 16){
      int b0 = b[0] & 0xFF;
      if((b0 & 0xFE) == 0xFC) return false; // IPv6 ULA fc00::/7
      if(b0 == 0xFE && ((b[1] & 0xC0) == 0x80)) return false; // fe80::/10
    }
    return true;
  }

  public static Result fetch(String rawUrl){
    Result r = new Result();
    if(!isSafeUrl(rawUrl)){
      r.err = "unsafe_url";
      return r;
    }
    String current = rawUrl.trim();
    for(int hop = 0; hop <= MAX_REDIRECTS; hop++){
      HttpURLConnection conn = null;
      try {
        if(!isSafeUrl(current)){
          r.err = "unsafe_redirect";
          return r;
        }
        URL url = new URL(current);
        InetAddress[] addrs = InetAddress.getAllByName(url.getHost());
        if(addrs == null || addrs.length == 0){
          r.err = "dns";
          return r;
        }
        for(InetAddress a : addrs){
          if(!isPublicAddress(a)){
            r.err = "private_ip";
            return r;
          }
        }
        conn = (HttpURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 16; Mobile) AppleWebKit/537.36 Newniverse/63");
        conn.setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5");
        conn.setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9");
        int code = conn.getResponseCode();
        if(code == 301 || code == 302 || code == 303 || code == 307 || code == 308){
          String loc = conn.getHeaderField("Location");
          if(loc == null || loc.trim().isEmpty()){
            r.err = "redirect_empty";
            return r;
          }
          current = new URL(url, loc.trim()).toString();
          continue;
        }
        if(code < 200 || code >= 300){
          r.err = "http_" + code;
          return r;
        }
        String ct = conn.getContentType();
        Charset cs = StandardCharsets.UTF_8;
        if(ct != null){
          int idx = ct.toLowerCase(Locale.US).indexOf("charset=");
          if(idx >= 0){
            String csName = ct.substring(idx + 8).split(";")[0].trim().replace("\"", "");
            try { cs = Charset.forName(csName); } catch(Exception ignored){}
          }
        }
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0, n;
        while((n = in.read(buf)) > 0){
          int keep = Math.min(n, MAX_BYTES - total);
          if(keep > 0){
            out.write(buf, 0, keep);
            total += keep;
          }
          if(total >= MAX_BYTES) break;
        }
        r.ok = true;
        r.finalUrl = current;
        r.html = new String(out.toByteArray(), cs);
        return r;
      } catch(Exception e){
        r.err = e.getClass().getSimpleName();
        return r;
      } finally {
        if(conn != null) try { conn.disconnect(); } catch(Exception ignored){}
      }
    }
    r.err = "too_many_redirects";
    return r;
  }
}
