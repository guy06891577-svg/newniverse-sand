package kr.newniverse.gallery;

import java.util.Locale;

/** 캡처·영수증·문서 사진을 폰 안에서만(인터넷 없이) 골라요. 0=일반 1=캡처 2=문서·영수증 */
final class DocClassifier {
  static final int NONE=0, CAPTURE=1, DOC=2;
  static int classify(String bucket,String relPath,String name,String mime,int w,int h,boolean video){
    if(video) return NONE;
    String b=low(bucket), p=low(relPath), n=low(name), m=low(mime);
    // 캡처: 스크린샷 폴더·이름
    if(has(b,"screenshot")||has(p,"screenshot")||has(b,"스크린샷")||has(p,"스크린샷")||has(p,"screen capture")||has(b,"screen capture")
       ||n.startsWith("screenshot")||n.startsWith("스크린샷")||n.startsWith("screen shot")||n.startsWith("capture_")||n.startsWith("캡처")) return CAPTURE;
    // 문서·영수증: 폴더·이름 단서
    String[] docWords={"receipt","영수증","invoice","scan","스캔","document","문서","camscanner","office lens","adobe scan","계좌","통장","명세","bill","증명","계약","확인서","doc_"};
    for(String k:docWords) if(has(n,k)||has(p,k)||has(b,k)) return DOC;
    boolean camera=has(b,"camera")||has(p,"dcim/camera");
    // 다운로드·문서 폴더의 세로로 긴 그림(대개 받은 캡처·문서)
    if(!camera&&w>0&&h>0){
      double r=(double)Math.max(w,h)/Math.min(w,h);
      boolean portrait=h>w;
      boolean dl=has(p,"download")||has(b,"download")||has(p,"documents")||has(p,"kakaotalk")||has(b,"kakaotalk");
      if(dl&&portrait&&r>=1.38&&r<=1.46) return DOC;               // A4 비율
      if(portrait&&r>=1.9&&(m.endsWith("png")||dl)) return CAPTURE;   // 폰 화면 비율 PNG
    }
    return NONE;
  }
  private static String low(String s){ return s==null?"":s.toLowerCase(Locale.ROOT); }
  private static boolean has(String s,String k){ return s.contains(k); }
}
