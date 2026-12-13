package kr.newniverse.gallery;

import java.util.ArrayList;
import java.util.List;

/**
 * 빠른 편집 계산(안드로이드 없이 순수 자바, int[] ARGB 픽셀). JVM에서 시험해요.
 * 순서: 회전 → 가리기(모자이크·흐림) → 자르기 → 밝기.  좌표는 모두 「회전한 뒤 그림」 기준 0~1 비율.
 * 화면(index.html)의 미리보기도 같은 순서·같은 비율로 그려요.
 */
final class EditEngine {
  /** 저장 그림 최대 크기: 긴 변 4096px, 전체 1200만 화소(메모리 부족 방지) */
  static final int MAX_SIDE=4096; static final long MAX_PX=12_000_000L;
  /** 모자이크 칸 = 긴 변/48, 흐림 반경 = 긴 변/90 (화면과 같아요) */
  static final double MOSAIC_DIV=48.0, BLUR_DIV=90.0;

  static final class Stroke {
    final boolean blur; final double r; final double[] pts; // pts: x0,y0,x1,y1… (0~1), r: 긴 변 대비 반지름
    Stroke(boolean blur,double r,double[] pts){ this.blur=blur; this.r=r; this.pts=pts; }
  }
  static final class Spec {
    int rot=0;                       // 0·90·180·270 (시계 방향)
    double cx=0,cy=0,cw=1,ch=1;      // 자르기(회전 뒤 기준)
    int bright=0;                    // -100~100
    final List<Stroke> strokes=new ArrayList<>();
    boolean isIdentity(){ return rot%360==0&&cx<=0&&cy<=0&&cw>=1&&ch>=1&&bright==0&&strokes.isEmpty(); }
  }
  static final class Img { int[] px; int w,h; Img(int[] p,int w,int h){ px=p; this.w=w; this.h=h; } }

  /** 원본 크기 → 디코딩할 크기(비율 유지, 긴 변·전체 화소 제한) */
  static int[] fitSize(int w,int h){
    if(w<=0||h<=0) return new int[]{w,h};
    double f=1.0;
    int m=Math.max(w,h); if(m>MAX_SIDE) f=Math.min(f,MAX_SIDE/(double)m);
    double px=(double)w*h*f*f; if(px>MAX_PX) f=f*Math.sqrt(MAX_PX/px);
    if(f>=1.0) return new int[]{w,h};
    return new int[]{Math.max(1,(int)Math.floor(w*f)),Math.max(1,(int)Math.floor(h*f))};
  }

  static Img apply(Img in,Spec s){
    Img a=rotate(in,s.rot);
    in.px=null;
    if(!s.strokes.isEmpty()) mask(a,s.strokes);
    a=crop(a,s.cx,s.cy,s.cw,s.ch);
    if(s.bright!=0) brightness(a,s.bright);
    return a;
  }

  static Img rotate(Img a,int deg){
    int d=((deg%360)+360)%360;
    if(d==0) return new Img(a.px,a.w,a.h);
    int w=a.w,h=a.h; int[] src=a.px;
    if(d==180){ int[] o=new int[w*h]; for(int i=0,n=w*h;i<n;i++) o[n-1-i]=src[i]; return new Img(o,w,h); }
    int[] o=new int[w*h]; int nw=h, nh=w;
    for(int y=0;y<h;y++){ int row=y*w; for(int x=0;x<w;x++){
      int nx,ny; if(d==90){ nx=h-1-y; ny=x; } else { nx=y; ny=w-1-x; }
      o[ny*nw+nx]=src[row+x]; } }
    return new Img(o,nw,nh);
  }

  /** 자르기 사각형(비율) → 픽셀 [x,y,w,h], 최소 1px, 그림 안으로 */
  static int[] cropRect(int w,int h,double cx,double cy,double cw,double ch){
    cx=clamp(cx,0,1); cy=clamp(cy,0,1); cw=clamp(cw,0,1-cx); ch=clamp(ch,0,1-cy);
    int x=(int)Math.round(cx*w), y=(int)Math.round(cy*h);
    int rw=(int)Math.round(cw*w), rh=(int)Math.round(ch*h);
    x=Math.min(Math.max(0,x),w-1); y=Math.min(Math.max(0,y),h-1);
    rw=Math.max(1,Math.min(rw,w-x)); rh=Math.max(1,Math.min(rh,h-y));
    return new int[]{x,y,rw,rh};
  }
  static Img crop(Img a,double cx,double cy,double cw,double ch){
    if(cx<=0&&cy<=0&&cw>=1&&ch>=1) return a;
    int[] r=cropRect(a.w,a.h,cx,cy,cw,ch);
    int[] o=new int[r[2]*r[3]];
    for(int y=0;y<r[3];y++) System.arraycopy(a.px,(r[1]+y)*a.w+r[0],o,y*r[2],r[2]);
    return new Img(o,r[2],r[3]);
  }

  /** 밝기: 색마다 곱하기(f = 1 + b/100×0.6 → 0.4~1.6). 화면의 CSS brightness(f)와 같은 식 */
  static double brightFactor(int b){ b=Math.max(-100,Math.min(100,b)); return 1.0+b/100.0*0.6; }
  static void brightness(Img a,int b){
    double f=brightFactor(b); int[] lut=new int[256];
    for(int i=0;i<256;i++) lut[i]=(int)Math.max(0,Math.min(255,Math.round(i*f)));
    int[] p=a.px; for(int i=0;i<p.length;i++){ int c=p[i]; p[i]=(c&0xFF000000)|(lut[(c>>16)&255]<<16)|(lut[(c>>8)&255]<<8)|lut[c&255]; }
  }

  /** 손가락으로 문지른 자리(둥근 선)를 표시해요. 1=모자이크 2=흐림 */
  static byte[] rasterize(int w,int h,List<Stroke> ss){
    byte[] m=new byte[w*h]; int L=Math.max(w,h);
    for(Stroke s:ss){
      double r=Math.max(1.0,s.r*L); byte v=(byte)(s.blur?2:1);
      double[] p=s.pts; int n=p.length/2; if(n==0) continue;
      for(int i=0;i<n;i++){
        double x1=p[2*i]*w, y1=p[2*i+1]*h, x0=i>0?p[2*i-2]*w:x1, y0=i>0?p[2*i-1]*h:y1;
        int bx0=(int)Math.floor(Math.min(x0,x1)-r), bx1=(int)Math.ceil(Math.max(x0,x1)+r), by0=(int)Math.floor(Math.min(y0,y1)-r), by1=(int)Math.ceil(Math.max(y0,y1)+r);
        bx0=Math.max(0,bx0); by0=Math.max(0,by0); bx1=Math.min(w-1,bx1); by1=Math.min(h-1,by1);
        double dx=x1-x0, dy=y1-y0, len2=dx*dx+dy*dy, r2=r*r;
        for(int y=by0;y<=by1;y++) for(int x=bx0;x<=bx1;x++){
          double px=x+0.5, py=y+0.5, t=len2>0?((px-x0)*dx+(py-y0)*dy)/len2:0; t=t<0?0:t>1?1:t;
          double ex=x0+t*dx-px, ey=y0+t*dy-py;
          if(ex*ex+ey*ey<=r2) m[y*w+x]=v;
        }
      }
    }
    return m;
  }

  static void mask(Img a,List<Stroke> ss){
    int w=a.w,h=a.h,L=Math.max(w,h); byte[] m=rasterize(w,h,ss);
    boolean anyM=false, anyB=false; int minx=w,miny=h,maxx=-1,maxy=-1;
    for(int y=0;y<h;y++) for(int x=0;x<w;x++){ byte v=m[y*w+x]; if(v!=0){ if(v==1) anyM=true; else anyB=true; if(x<minx)minx=x; if(x>maxx)maxx=x; if(y<miny)miny=y; if(y>maxy)maxy=y; } }
    if(maxx<0) return;
    int[] p=a.px;
    if(anyM){
      int bs=Math.max(4,(int)Math.round(L/MOSAIC_DIV));
      for(int by=(miny/bs)*bs;by<=maxy;by+=bs) for(int bx=(minx/bs)*bs;bx<=maxx;bx+=bs){
        int ex=Math.min(w,bx+bs), ey=Math.min(h,by+bs); boolean hit=false;
        for(int y=by;y<ey&&!hit;y++) for(int x=bx;x<ex;x++) if(m[y*w+x]==1){ hit=true; break; }
        if(!hit) continue;
        long sr=0,sg=0,sb=0; int n=0;
        for(int y=by;y<ey;y++) for(int x=bx;x<ex;x++){ int c=p[y*w+x]; sr+=(c>>16)&255; sg+=(c>>8)&255; sb+=c&255; n++; }
        int avg=0xFF000000|((int)(sr/n)<<16)|((int)(sg/n)<<8)|(int)(sb/n);
        for(int y=by;y<ey;y++) for(int x=bx;x<ex;x++) if(m[y*w+x]==1) p[y*w+x]=avg;
      }
    }
    if(anyB){
      int rad=Math.max(2,(int)Math.round(L/BLUR_DIV));
      int x0=Math.max(0,minx-rad*3), y0=Math.max(0,miny-rad*3), x1=Math.min(w-1,maxx+rad*3), y1=Math.min(h-1,maxy+rad*3);
      int rw=x1-x0+1, rh=y1-y0+1; int[] sub=new int[rw*rh];
      for(int y=0;y<rh;y++) System.arraycopy(p,(y0+y)*w+x0,sub,y*rw,rw);
      for(int k=0;k<3;k++){ boxH(sub,rw,rh,rad); boxV(sub,rw,rh,rad); }
      for(int y=0;y<rh;y++) for(int x=0;x<rw;x++){ int gi=(y0+y)*w+x0+x; if(m[gi]==2) p[gi]=sub[y*rw+x]; }
    }
  }
  private static void boxH(int[] a,int w,int h,int r){
    int[] row=new int[w]; int d=2*r+1;
    for(int y=0;y<h;y++){
      int o=y*w; long sr=0,sg=0,sb=0;
      for(int i=-r;i<=r;i++){ int c=a[o+Math.min(w-1,Math.max(0,i))]; sr+=(c>>16)&255; sg+=(c>>8)&255; sb+=c&255; }
      for(int x=0;x<w;x++){
        row[x]=0xFF000000|((int)(sr/d)<<16)|((int)(sg/d)<<8)|(int)(sb/d);
        int ci=a[o+Math.min(w-1,x+r+1)], co=a[o+Math.max(0,x-r)];
        sr+=((ci>>16)&255)-((co>>16)&255); sg+=((ci>>8)&255)-((co>>8)&255); sb+=(ci&255)-(co&255);
      }
      System.arraycopy(row,0,a,o,w);
    }
  }
  private static void boxV(int[] a,int w,int h,int r){
    int[] col=new int[h]; int d=2*r+1;
    for(int x=0;x<w;x++){
      long sr=0,sg=0,sb=0;
      for(int i=-r;i<=r;i++){ int c=a[Math.min(h-1,Math.max(0,i))*w+x]; sr+=(c>>16)&255; sg+=(c>>8)&255; sb+=c&255; }
      for(int y=0;y<h;y++){
        col[y]=0xFF000000|((int)(sr/d)<<16)|((int)(sg/d)<<8)|(int)(sb/d);
        int ci=a[Math.min(h-1,y+r+1)*w+x], co=a[Math.max(0,y-r)*w+x];
        sr+=((ci>>16)&255)-((co>>16)&255); sg+=((ci>>8)&255)-((co>>8)&255); sb+=(ci&255)-(co&255);
      }
      for(int y=0;y<h;y++) a[y*w+x]=col[y];
    }
  }
  static double clamp(double v,double a,double b){ return v<a?a:v>b?b:v; }
}
