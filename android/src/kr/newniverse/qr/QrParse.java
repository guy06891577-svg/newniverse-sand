package kr.newniverse.qr;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * v60/갤러리 v3 QR 내용 나누기 (순수 자바, 안드로이드 없이 시험).
 * v61/갤러리 v4: 앱 전용 연결(bambulab:// 같은 사용자 지정 scheme)은 app, 앞부분(scheme·www) 없는 주소(naver.com)도 url.
 * 읽은 글자를 종류(url·wifi·tel·sms·email·geo·contact·text·app)로 나누고, 화면에 보여 줄 칸과 조심할 점(경고)을 정해요.
 * 여기서는 아무것도 열지 않아요. 여는 것은 사용자가 「열기」 같은 단추를 눌렀을 때만이에요.
 */
public final class QrParse {
  private QrParse(){}

  public static final class Field {
    public final String label, value; public final boolean secret;
    public Field(String l,String v,boolean s){ label=l; value=v; secret=s; }
  }

  public static final class Result {
    public String kind="text";
    public String raw="";
    public String title="글자";
    /** 크게 보여 줄 내용 (주소는 전체 주소) */
    public String main="";
    public final List<Field> fields=new ArrayList<>();
    public final List<String> warnings=new ArrayList<>();
    // url
    public String url="";      // 열 수 있는 http/https 주소 (아니면 "")
    public String host="";
    // wifi
    public String ssid="", password="", security="", authLabel=""; public boolean hidden=false;
    // tel / sms / email
    public String phone="", body="", email="", subject="";
    // geo
    public String lat="", lng="", place="";
    // app (앱 전용 연결)
    public String appUri="";  // 「앱으로 열기」를 눌렀을 때 ACTION_VIEW 로 열 연결 (아니면 "")
    public String scheme="";  // 소문자 scheme
  }

  /** 짧게 줄인 주소 서비스 (어디로 가는지 바로 알 수 없음) */
  static final String[] SHORT={
    "bit.ly","bitly.com","tinyurl.com","t.co","goo.gl","ow.ly","is.gd","buff.ly","cutt.ly","rebrand.ly","shorturl.at","tiny.cc","rb.gy","v.gd",
    "han.gl","vo.la","me2.do","url.kr","naver.me","abit.ly","buly.kr","tuney.kr","dokdo.in","muz.so","c11.kr","bit.do","t.ly","s.id","qrco.de","q-r.to","qr.codes"
  };

  public static Result parse(String rawIn){
    Result r=new Result();
    String raw=rawIn==null?"":rawIn;
    if(raw.startsWith("\uFEFF")) raw=raw.substring(1);
    r.raw=raw;
    String t=raw.trim();
    if(t.isEmpty()){ r.kind="text"; r.title="빈 QR"; r.main=""; return r; }
    String low=t.toLowerCase(Locale.US);

    if(low.startsWith("wifi:")){ wifi(r,t.substring(5)); return r; }
    if(low.startsWith("http://")||low.startsWith("https://")){ url(r,t); return r; }
    if(low.startsWith("www.")&&!hasSpace(t)&&t.indexOf('.')!=t.length()-1){ url(r,"https://"+t); r.raw=raw; return r; }
    if(low.startsWith("tel:")){ tel(r,t.substring(4)); return r; }
    if(low.startsWith("smsto:")||low.startsWith("sms:")){ sms(r,t.substring(t.indexOf(':')+1),low.startsWith("smsto:")); return r; }
    if(low.startsWith("mailto:")){ mail(r,t.substring(7)); return r; }
    if(low.startsWith("matmsg:")){ matmsg(r,t.substring(7)); return r; }
    if(low.startsWith("geo:")){ geo(r,t.substring(4)); return r; }
    if(low.startsWith("begin:vcard")||low.startsWith("mecard:")){ contact(r,t); return r; }
    // 인터넷 주소도 아는 종류도 아닌 「scheme:…」 모양
    int c=schemeEnd(t);
    if(c>0){
      String sch=low.substring(0,c);
      if(isDangerous(sch)){
        // 위험한 연결은 지금처럼 열지 않고 글자로만 보여 줌
        r.kind="text"; r.title="글자"; r.main=t;
        r.warnings.add("인터넷 주소가 아닌 연결이에요. 어떤 앱이 열리는지 알 수 없으니 조심해 주세요.");
        return r;
      }
      if(t.startsWith("://",c)&&t.length()>c+3&&!hasSpace(t)&&!hasCtrl(t)){ app(r,t,sch); return r; }
      // 「://」 없는 「메모: 장보기」 같은 글자는 글자로 둠
    }
    if(looksPhone(t)){ tel(r,t); r.raw=raw; return r; }
    // 앞부분(scheme·www) 없는 주소: naver.com, example.co.kr/path
    if(looksBareDomain(t)){ url(r,"https://"+t); r.raw=raw; return r; }
    r.kind="text"; r.title="글자"; r.main=t;
    return r;
  }

  static boolean hasCtrl(String s){ for(int i=0;i<s.length();i++) if(s.charAt(i)<0x20||s.charAt(i)==0x7f) return true; return false; }

  /** 「scheme:」의 콜론 위치. scheme 모양(글자로 시작, 글자·숫자·+ - ., 2~40자, 숫자만은 아님)이 아니면 -1 */
  static int schemeEnd(String t){
    int c=t.indexOf(':');
    if(c<2||c>40) return -1;
    if(!t.substring(0,c).matches("[A-Za-z][A-Za-z0-9+.\\-]*")) return -1;
    return c;
  }

  /** 열면 위험한 연결: 스크립트·다른 앱 부품 직접 부르기·폰 안 파일·앱 설치·파일 전송 등 */
  static final String[] DANGER={
    "javascript","intent","file","data","content","market","ftp","android-app","about","blob","jar","vbscript","chrome","chrome-extension",
    "view-source","filesystem","resource","ws","wss","shell","app-settings","ms-settings","package","itms-services","feed","smb","ssh","sftp","ldap"
  };
  static boolean isDangerous(String sch){ for(String d:DANGER) if(d.equals(sch)) return true; return false; }

  static void app(Result r,String t,String sch){
    r.kind="app"; r.title="앱 연결"; r.main=t; r.appUri=t; r.scheme=sch;
    r.fields.add(new Field("연결 방식",sch+"://",false));
  }

  /** 알려진 최상위 도메인 (흔한 일반 도메인 + 모든 나라 코드) */
  static final String GTLD=" com net org edu gov mil int info biz name pro mobi asia tel travel jobs cat aero coop museum post xxx app dev page link site online shop store cloud tech blog news live art design space website xyz top club vip icu one fun life world today email group company center network solutions digital media studio agency photo photos video wiki work zone team io ai co me tv cc gg fm ly gl so to pm re ws im je ac sh mn tk ml ga cf gq ";
  static final String CCTLD=" ac ad ae af ag ai al am ao aq ar as at au aw ax az ba bb bd be bf bg bh bi bj bl bm bn bo bq br bs bt bv bw by bz ca cc cd cf cg ch ci ck cl cm cn co cr cu cv cw cx cy cz de dj dk dm do dz ec ee eg eh er es et eu fi fj fk fm fo fr ga gb gd ge gf gg gh gi gl gm gn gp gq gr gs gt gu gw gy hk hm hn hr ht hu id ie il im in io iq ir is it je jm jo jp ke kg kh ki km kn kp kr kw ky kz la lb lc li lk lr ls lt lu lv ly ma mc md me mf mg mh mk ml mm mn mo mp mq mr ms mt mu mv mw mx my mz na nc ne nf ng ni nl no np nr nu nz om pa pe pf pg ph pk pl pm pn pr ps pt pw py qa re ro rs ru rw sa sb sc sd se sg sh si sj sk sl sm sn so sr ss st su sv sx sy sz tc td tf tg th tj tk tl tm tn to tr tt tv tw tz ua ug uk us uy uz va vc ve vg vi vn vu wf ws ye yt za zm zw ";
  static boolean knownTld(String tld){
    if(tld.length()<2) return false;
    if(tld.startsWith("xn--")) return tld.length()>4;
    if(!tld.matches("[a-z]{2,24}")) return false;
    return GTLD.contains(" "+tld+" ")||CCTLD.contains(" "+tld+" ");
  }
  static final java.util.regex.Pattern LABEL=java.util.regex.Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");

  /** scheme·www 없이 도메인으로 시작하는 주소인지: 공백·@ 없음, 호스트가 점 있는 영문 도메인, 끝이 알려진 최상위 도메인 */
  static boolean looksBareDomain(String t){
    if(t.isEmpty()||t.length()>2048||hasSpace(t)||hasCtrl(t)) return false;
    if(t.indexOf('@')>=0) return false;   // 이메일은 주소로 보지 않음
    String low=t.toLowerCase(Locale.US);
    int e=low.length();
    for(char ch:new char[]{'/','?','#'}){ int k=low.indexOf(ch); if(k>=0&&k<e) e=k; }
    String host=low.substring(0,e);
    int pc=host.indexOf(':');
    if(pc>=0){ if(!host.substring(pc+1).matches("\\d{1,5}")) return false; host=host.substring(0,pc); }
    if(host.endsWith(".")) host=host.substring(0,host.length()-1);
    if(host.length()<4||host.length()>253||host.indexOf('.')<0) return false;
    String[] ls=host.split("\\.",-1);
    if(ls.length<2) return false;
    for(String l:ls) if(!LABEL.matcher(l).matches()) return false;
    // 첫 칸이 숫자뿐인 것은 IP 주소 모양이라 넣지 않음
    if(ls[0].matches("\\d+")) return false;
    return knownTld(ls[ls.length-1]);
  }

  static boolean hasSpace(String s){ for(int i=0;i<s.length();i++) if(Character.isWhitespace(s.charAt(i))) return true; return false; }

  static boolean looksPhone(String t){
    if(!t.matches("[+]?[0-9][0-9 \\-().]{6,20}")) return false;
    int d=0; for(int i=0;i<t.length();i++) if(Character.isDigit(t.charAt(i))) d++;
    return d>=8&&d<=15;
  }

  /* ---------------- 주소 ---------------- */
  static void url(Result r,String u){
    r.kind="url"; r.title="인터넷 주소"; r.main=u;
    String low=u.toLowerCase(Locale.US);
    boolean https=low.startsWith("https://");
    String host="";
    try{
      URI x=new URI(u.replace(" ","%20"));
      host=x.getHost()==null?"":x.getHost().toLowerCase(Locale.US);
      String ui=x.getRawUserInfo();
      if(ui!=null&&!ui.isEmpty()) r.warnings.add("주소 안에 「@」 앞부분이 있어요. 실제로는 「@」 뒤의 "+(host.isEmpty()?"곳":"「"+host+"」")+"(으)로 가요.");
    }catch(Exception e){
      // 자바가 못 읽는 주소: 손으로 호스트만 뽑음
      String rest=u.substring(u.indexOf("//")+2); int e2=rest.length();
      for(char ch:new char[]{'/','?','#'}){ int k=rest.indexOf(ch); if(k>=0&&k<e2) e2=k; }
      host=rest.substring(0,e2).toLowerCase(Locale.US); int at=host.lastIndexOf('@'); if(at>=0) host=host.substring(at+1);
      int pc=host.indexOf(':'); if(pc>=0) host=host.substring(0,pc);
    }
    if(host.endsWith(".")) host=host.substring(0,host.length()-1);
    r.host=host;
    boolean okHost=!host.isEmpty();
    if(okHost) r.url=u;
    if(!okHost){ r.warnings.add("주소 모양을 알아보기 어려워요. 열기 전에 한 번 더 확인해 주세요."); }
    if(!https) r.warnings.add("보안 연결(https)이 아닌 주소예요. 입력한 내용이 그대로 보일 수 있으니 조심해 주세요.");
    if(isShort(host)) r.warnings.add("짧게 줄인 주소예요. 어디로 가는지 바로 알 수 없으니 모르는 곳이면 열지 않는 게 좋아요.");
    if(host.startsWith("xn--")||host.contains(".xn--")) r.warnings.add("영문·숫자로 바뀐 외국 글자 주소예요. 익숙한 곳과 비슷해 보여도 다른 곳일 수 있어요.");
    if(!r.fields.isEmpty()) r.fields.clear();
    if(!host.isEmpty()) r.fields.add(new Field("사이트",host,false));
  }

  static boolean isShort(String host){
    for(String s:SHORT) if(host.equals(s)||host.endsWith("."+s)) return true;
    return false;
  }

  /* ---------------- 와이파이 ---------------- */
  static void wifi(Result r,String s){
    r.kind="wifi"; r.title="와이파이";
    // 칸: T(보안) S(이름) P(비밀번호) H(숨김). 값 안의 \; \: \\ \" \, 는 글자 그대로
    List<String> parts=splitEsc(s,';');
    for(String p:parts){
      if(p.length()<2||p.charAt(1)!=':') continue;
      char k=Character.toUpperCase(p.charAt(0)); String v=unescape(p.substring(2));
      if(k=='S') r.ssid=unquote(v);
      else if(k=='P') r.password=unquote(v);
      else if(k=='T') r.security=v.trim();
      else if(k=='H') r.hidden="true".equalsIgnoreCase(v.trim());
    }
    String T=r.security.toUpperCase(Locale.US);
    if(T.isEmpty()||T.equals("NOPASS")) r.authLabel=r.password.isEmpty()?"비밀번호 없음":"WPA/WPA2";
    else if(T.equals("WEP")) r.authLabel="WEP";
    else if(T.startsWith("WPA3")||T.equals("SAE")) r.authLabel="WPA3";
    else if(T.startsWith("WPA")) r.authLabel="WPA/WPA2";
    else r.authLabel=r.security;
    r.main=r.ssid;
    r.fields.add(new Field("와이파이 이름",r.ssid.isEmpty()?"(이름 없음)":r.ssid,false));
    r.fields.add(new Field("보안",r.authLabel,false));
    if(!r.password.isEmpty()) r.fields.add(new Field("비밀번호",r.password,true));
    if(r.hidden) r.fields.add(new Field("숨겨진 네트워크","예",false));
    if(r.ssid.isEmpty()) r.warnings.add("와이파이 이름이 없는 QR이에요.");
    if("WEP".equals(r.authLabel)) r.warnings.add("오래된 보안 방식(WEP)을 쓰는 와이파이예요.");
    if("비밀번호 없음".equals(r.authLabel)) r.warnings.add("비밀번호가 없는 와이파이예요. 오가는 내용이 보호되지 않을 수 있어요.");
  }

  static List<String> splitEsc(String s,char sep){
    List<String> out=new ArrayList<>(); StringBuilder b=new StringBuilder(); boolean inQ=false;
    for(int i=0;i<s.length();i++){ char c=s.charAt(i);
      if(c=='\\'&&i+1<s.length()){ b.append(c).append(s.charAt(++i)); continue; }
      if(c=='"'&&(b.length()==2&&b.charAt(1)==':'||inQ)) inQ=!inQ;
      if(c==sep&&!inQ){ out.add(b.toString()); b.setLength(0); continue; }
      b.append(c); }
    if(b.length()>0) out.add(b.toString());
    return out;
  }
  static String unescape(String s){
    StringBuilder b=new StringBuilder();
    for(int i=0;i<s.length();i++){ char c=s.charAt(i); if(c=='\\'&&i+1<s.length()){ b.append(s.charAt(++i)); } else b.append(c); }
    return b.toString();
  }
  static String unquote(String s){
    if(s.length()>=2&&s.startsWith("\"")&&s.endsWith("\"")) return s.substring(1,s.length()-1);
    return s;
  }

  /* ---------------- 전화 · 문자 · 메일 ---------------- */
  static void tel(Result r,String n){
    r.kind="tel"; r.title="전화번호";
    String p=dec(n).trim();
    int q=p.indexOf('?'); if(q>=0) p=p.substring(0,q);
    r.phone=p; r.main=p;
  }
  static void sms(Result r,String s,boolean smsto){
    r.kind="sms"; r.title="문자";
    String num=s, body="";
    if(smsto){ int k=s.indexOf(':'); if(k>=0){ num=s.substring(0,k); body=s.substring(k+1); } }
    else { int q=s.indexOf('?'); if(q>=0){ num=s.substring(0,q); String qs=s.substring(q+1);
        for(String kv:qs.split("&")){ int e=kv.indexOf('='); if(e>0&&kv.substring(0,e).equalsIgnoreCase("body")) body=dec(kv.substring(e+1)); } } }
    r.phone=dec(num).trim(); r.body=body; r.main=(r.phone.isEmpty()?"":r.phone+"\n")+body;
    if(!r.phone.isEmpty()) r.fields.add(new Field("받는 번호",r.phone,false));
    if(!body.isEmpty()) r.fields.add(new Field("내용",body,false));
  }
  static void mail(Result r,String s){
    r.kind="email"; r.title="이메일";
    String to=s, q=""; int k=s.indexOf('?'); if(k>=0){ to=s.substring(0,k); q=s.substring(k+1); }
    r.email=dec(to).trim();
    for(String kv:q.split("&")){ int e=kv.indexOf('='); if(e<=0) continue; String key=kv.substring(0,e).toLowerCase(Locale.US), v=dec(kv.substring(e+1));
      if(key.equals("subject")) r.subject=v; else if(key.equals("body")) r.body=v; }
    r.main=r.email;
    if(!r.subject.isEmpty()) r.fields.add(new Field("제목",r.subject,false));
    if(!r.body.isEmpty()) r.fields.add(new Field("내용",r.body,false));
  }
  static void matmsg(Result r,String s){
    r.kind="email"; r.title="이메일";
    for(String p:splitEsc(s,';')){
      int k=p.indexOf(':'); if(k<=0) continue; String key=p.substring(0,k).toUpperCase(Locale.US), v=unescape(p.substring(k+1));
      if(key.equals("TO")) r.email=v.trim(); else if(key.equals("SUB")) r.subject=v; else if(key.equals("BODY")) r.body=v;
    }
    r.main=r.email;
    if(!r.subject.isEmpty()) r.fields.add(new Field("제목",r.subject,false));
    if(!r.body.isEmpty()) r.fields.add(new Field("내용",r.body,false));
  }

  /* ---------------- 위치 · 명함 ---------------- */
  static void geo(Result r,String s){
    r.kind="geo"; r.title="위치";
    String q=""; int k=s.indexOf('?'); String c=s; if(k>=0){ c=s.substring(0,k); q=s.substring(k+1); }
    String[] ll=c.split(",");
    if(ll.length>=2&&num(ll[0])&&num(ll[1])){ r.lat=ll[0].trim(); r.lng=ll[1].trim(); }
    for(String kv:q.split("&")){ int e=kv.indexOf('='); if(e>0&&kv.substring(0,e).equalsIgnoreCase("q")){ String v=dec(kv.substring(e+1));
        int b=v.indexOf('('); if(b>=0&&v.endsWith(")")) r.place=v.substring(b+1,v.length()-1); else if(!num(v.split(",")[0])) r.place=v; } }
    r.main=(r.place.isEmpty()?"":r.place+"\n")+(r.lat.isEmpty()?c:r.lat+", "+r.lng);
    if(r.lat.isEmpty()){ r.kind="text"; r.title="글자"; r.main=r.raw.trim(); }
  }
  static boolean num(String s){ try{ Double.parseDouble(s.trim()); return true; }catch(Exception e){ return false; } }

  static void contact(Result r,String s){
    r.kind="contact"; r.title="연락처";
    String name="", org="";
    if(s.toLowerCase(Locale.US).startsWith("mecard:")){
      for(String p:splitEsc(s.substring(7),';')){ int k=p.indexOf(':'); if(k<=0) continue; String key=p.substring(0,k).toUpperCase(Locale.US), v=unescape(p.substring(k+1));
        if(key.equals("N")) name=v.replace(","," ").trim();
        else if(key.equals("TEL")&&r.phone.isEmpty()) r.phone=v.trim();
        else if(key.equals("EMAIL")&&r.email.isEmpty()) r.email=v.trim();
        else if(key.equals("ORG")) org=v.trim(); }
    } else {
      for(String line:s.split("\\r?\\n")){
        int k=line.indexOf(':'); if(k<=0) continue; String key=line.substring(0,k).toUpperCase(Locale.US), v=line.substring(k+1).trim();
        String base=key.contains(";")?key.substring(0,key.indexOf(';')):key;
        if(base.equals("FN")&&name.isEmpty()) name=v;
        else if(base.equals("N")&&name.isEmpty()) name=v.replace(";"," ").trim();
        else if(base.equals("TEL")&&r.phone.isEmpty()) r.phone=v;
        else if(base.equals("EMAIL")&&r.email.isEmpty()) r.email=v;
        else if(base.equals("ORG")&&org.isEmpty()) org=v.replace(";"," ").trim();
      }
    }
    r.main=name.isEmpty()?(r.phone.isEmpty()?r.email:r.phone):name;
    if(!name.isEmpty()) r.fields.add(new Field("이름",name,false));
    if(!org.isEmpty()) r.fields.add(new Field("회사",org,false));
    if(!r.phone.isEmpty()) r.fields.add(new Field("전화번호",r.phone,false));
    if(!r.email.isEmpty()) r.fields.add(new Field("이메일",r.email,false));
    if(r.main.isEmpty()){ r.kind="text"; r.title="글자"; r.main=s; r.fields.clear(); }
  }

  static String dec(String s){
    try{ return java.net.URLDecoder.decode(s.replace("+","%2B"),"UTF-8"); }catch(Exception e){ return s; }
  }

  /** 화면(웹)이나 기록용 JSON */
  public static String toJson(Result r){
    StringBuilder b=new StringBuilder("{");
    kv(b,"kind",r.kind); b.append(','); kv(b,"title",r.title); b.append(','); kv(b,"main",r.main); b.append(','); kv(b,"raw",r.raw);
    b.append(",\"fields\":[");
    for(int i=0;i<r.fields.size();i++){ Field f=r.fields.get(i); if(i>0) b.append(','); b.append('{'); kv(b,"label",f.label); b.append(','); kv(b,"value",f.value); b.append(",\"secret\":").append(f.secret).append('}'); }
    b.append("],\"warnings\":[");
    for(int i=0;i<r.warnings.size();i++){ if(i>0) b.append(','); b.append(q(r.warnings.get(i))); }
    b.append(']');
    for(String[] x:new String[][]{{"url",r.url},{"host",r.host},{"ssid",r.ssid},{"password",r.password},{"auth",r.authLabel},{"phone",r.phone},{"body",r.body},{"email",r.email},{"subject",r.subject},{"lat",r.lat},{"lng",r.lng},{"place",r.place}}){ b.append(','); kv(b,x[0],x[1]); }
    b.append(",\"hidden\":").append(r.hidden);
    return b.append('}').toString();
  }
  static void kv(StringBuilder b,String k,String v){ b.append(q(k)).append(':').append(q(v)); }
  public static String q(String s){
    if(s==null) return "\"\"";
    StringBuilder b=new StringBuilder("\"");
    for(int i=0;i<s.length();i++){ char c=s.charAt(i);
      switch(c){ case '"': b.append("\\\""); break; case '\\': b.append("\\\\"); break; case '\n': b.append("\\n"); break; case '\r': b.append("\\r"); break; case '\t': b.append("\\t"); break;
        case '<': b.append("\\u003c"); break; case '>': b.append("\\u003e"); break; case '&': b.append("\\u0026"); break;
        default: if(c<0x20) b.append(String.format("\\u%04x",(int)c)); else b.append(c); } }
    return b.append('"').toString();
  }
}
