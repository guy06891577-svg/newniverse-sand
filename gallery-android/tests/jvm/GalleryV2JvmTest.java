package kr.newniverse.gallery;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** 갤러리 v2 순수 자바 부분 시험: 편집 계산·문서 분류·메모 저장. 실행: tests/jvm/run.sh */
public class GalleryV2JvmTest {
  static int pass=0, fail=0; static List<String> fails=new ArrayList<>();
  static void ok(boolean c,String n){ if(c){ pass++; } else { fail++; fails.add(n); } System.out.println((c?"PASS ":"FAIL ")+n); }
  static int r(int c){ return (c>>16)&255; } static int g(int c){ return (c>>8)&255; } static int b(int c){ return c&255; }
  static int rgb(int r,int g,int b){ return 0xFF000000|(r<<16)|(g<<8)|b; }

  /** 4분면 색 그림: 왼위 빨강 오위 초록 왼아래 파랑 오아래 흰색 */
  static EditEngine.Img quad(int w,int h){
    int[] p=new int[w*h];
    for(int y=0;y<h;y++) for(int x=0;x<w;x++){ boolean L=x<w/2, T=y<h/2; p[y*w+x]=T?(L?rgb(255,0,0):rgb(0,255,0)):(L?rgb(0,0,255):rgb(255,255,255)); }
    return new EditEngine.Img(p,w,h);
  }
  static int at(EditEngine.Img a,double fx,double fy){ return a.px[(int)(fy*a.h)*a.w+(int)(fx*a.w)]; }

  public static void main(String[] args) throws Exception {
    String outDir=args.length>0?args[0]:"/tmp";
    // ---------- 회전 ----------
    EditEngine.Img q=quad(40,20);
    EditEngine.Img r90=EditEngine.rotate(q,90);
    ok(r90.w==20&&r90.h==40,"rotate90 size 40x20 -> 20x40");
    ok(at(r90,0.25,0.25)==rgb(0,0,255),"rotate90: top-left becomes blue (old bottom-left)");
    ok(at(r90,0.75,0.25)==rgb(255,0,0),"rotate90: top-right becomes red");
    ok(at(r90,0.75,0.75)==rgb(0,255,0),"rotate90: bottom-right becomes green");
    EditEngine.Img r180=EditEngine.rotate(quad(40,20),180);
    ok(r180.w==40&&at(r180,0.25,0.25)==rgb(255,255,255),"rotate180: top-left white");
    EditEngine.Img r270=EditEngine.rotate(quad(40,20),270);
    ok(r270.w==20&&r270.h==40&&at(r270,0.25,0.25)==rgb(0,255,0),"rotate270: top-left green");
    EditEngine.Img r360=EditEngine.rotate(quad(40,20),-360);
    ok(r360.w==40&&at(r360,0.25,0.25)==rgb(255,0,0),"rotate -360 = identity");
    EditEngine.Img four=quad(30,18); for(int i=0;i<4;i++) four=EditEngine.rotate(four,90);
    ok(java.util.Arrays.equals(four.px,quad(30,18).px),"rotate 90 x4 = original");

    // ---------- 자르기 ----------
    EditEngine.Img c=EditEngine.crop(quad(100,60),0.5,0,0.5,0.5);
    ok(c.w==50&&c.h==30,"crop right-top half size 50x30");
    boolean allGreen=true; for(int v:c.px) if(v!=rgb(0,255,0)) allGreen=false;
    ok(allGreen,"crop right-top = all green");
    int[] cr=EditEngine.cropRect(100,60,0.9,0.9,0.5,0.5);
    ok(cr[0]==90&&cr[1]==54&&cr[2]==10&&cr[3]==6,"crop rect clamped inside image");
    int[] tiny=EditEngine.cropRect(100,60,0.999,0.999,0,0);
    ok(tiny[2]>=1&&tiny[3]>=1,"crop rect never zero");
    ok(EditEngine.crop(q,0,0,1,1)==q,"full crop = no copy");

    // ---------- 밝기 ----------
    EditEngine.Img br=new EditEngine.Img(new int[]{rgb(100,50,200),0x80102030},2,1);
    EditEngine.brightness(br,50);
    ok(r(br.px[0])==130&&g(br.px[0])==65&&b(br.px[0])==255,"brightness +50 -> x1.3 clamped");
    ok((br.px[1]>>>24)==0x80,"brightness keeps alpha");
    EditEngine.Img dk=new EditEngine.Img(new int[]{rgb(100,50,200)},1,1); EditEngine.brightness(dk,-100);
    ok(r(dk.px[0])==40&&g(dk.px[0])==20&&b(dk.px[0])==80,"brightness -100 -> x0.4");
    ok(Math.abs(EditEngine.brightFactor(0)-1)<1e-9&&Math.abs(EditEngine.brightFactor(999)-1.6)<1e-9,"bright factor range");

    // ---------- 가리기(모자이크·흐림) ----------
    int W=480,H=320; int[] grad=new int[W*H];
    for(int y=0;y<H;y++) for(int x=0;x<W;x++) grad[y*W+x]=rgb((x*255)/W,(y*255)/H,((x^y)&16)!=0?255:0);
    EditEngine.Img m=new EditEngine.Img(grad.clone(),W,H);
    List<EditEngine.Stroke> ss=new ArrayList<>();
    ss.add(new EditEngine.Stroke(false,0.05,new double[]{0.2,0.5,0.4,0.5}));
    EditEngine.mask(m,ss);
    // 칸(10px) 안 픽셀이 모두 같은 색인지
    int bs=(int)Math.round(480/48.0); int bx=(int)(0.3*W)/bs*bs, by=(int)(0.5*H)/bs*bs; boolean same=true;
    for(int y=by;y<by+bs;y++) for(int x=bx;x<bx+bs;x++) if(m.px[y*W+x]!=m.px[by*W+bx]) same=false;
    ok(same,"mosaic: block inside stroke is uniform");
    ok(m.px[by*W+bx]!=grad[by*W+bx]||m.px[(by+bs-1)*W+bx+bs-1]!=grad[(by+bs-1)*W+bx+bs-1],"mosaic: pixels changed");
    ok(m.px[10*W+10]==grad[10*W+10]&&m.px[300*W+470]==grad[300*W+470],"mosaic: outside untouched");
    byte[] ras=EditEngine.rasterize(W,H,ss);
    ok(ras[(int)(0.5*H)*W+(int)(0.3*W)]==1&&ras[(int)(0.5*H)*W+(int)(0.47*W)]==0,"stroke capsule coverage");
    EditEngine.Img bl=new EditEngine.Img(grad.clone(),W,H);
    List<EditEngine.Stroke> sb=new ArrayList<>(); sb.add(new EditEngine.Stroke(true,0.06,new double[]{0.7,0.3}));
    EditEngine.mask(bl,sb);
    int cx=(int)(0.7*W), cy=(int)(0.3*H);
    // 흐림: 줄무늬(파랑 0/255)가 중간값으로 섞여야 해요
    int bb=b(bl.px[cy*W+cx]); ok(bb>40&&bb<215,"blur: stripes mixed (b="+bb+")");
    ok(bl.px[cy*W+10]==grad[cy*W+10],"blur: outside untouched");

    // ---------- 전체 순서 ----------
    EditEngine.Spec s=new EditEngine.Spec(); s.rot=90; s.cx=0; s.cy=0; s.cw=1; s.ch=0.5; s.bright=0;
    EditEngine.Img all=EditEngine.apply(quad(40,20),s);
    ok(all.w==20&&all.h==20,"apply rot90+crop top half -> 20x20");
    boolean topOk=at(all,0.25,0.5)==rgb(0,0,255)&&at(all,0.75,0.5)==rgb(255,0,0);
    ok(topOk,"apply: crop uses rotated coordinates");
    ok(new EditEngine.Spec().isIdentity()&&!s.isIdentity(),"identity spec check");

    // ---------- 크기 제한(메모리) ----------
    int[] f1=EditEngine.fitSize(8000,6000); ok(Math.max(f1[0],f1[1])<=4096&&(long)f1[0]*f1[1]<=12_000_000L,"fit 48MP -> <=4096 & <=12MP ("+f1[0]+"x"+f1[1]+")");
    int[] f2=EditEngine.fitSize(4000,3000); ok(f2[0]==4000&&f2[1]==3000,"fit 12MP stays");
    int[] f3=EditEngine.fitSize(4096,4096); ok((long)f3[0]*f3[1]<=12_000_000L&&Math.abs(f3[0]-f3[1])<=1,"fit square capped by pixels");
    int[] f4=EditEngine.fitSize(1080,20000); ok(f4[1]<=4096&&Math.abs((double)f4[0]/f4[1]-1080/20000.0)<0.01,"fit tall screenshot keeps ratio");
    int[] f5=EditEngine.fitSize(16384,12288);
    long big=System.nanoTime(); EditEngine.Img huge=EditEngine.apply(new EditEngine.Img(new int[f5[0]*f5[1]],f5[0],f5[1]),s);
    ok(huge.w>0,"apply on capped 200MP-source size ok ("+f5[0]+"x"+f5[1]+", "+(System.nanoTime()-big)/1000000+"ms)");

    // ---------- 눈으로 볼 결과 그림 ----------
    EditEngine.Spec s2=new EditEngine.Spec(); s2.rot=90; s2.cx=0.1; s2.cy=0.1; s2.cw=0.8; s2.ch=0.6; s2.bright=30;
    s2.strokes.add(new EditEngine.Stroke(false,0.04,new double[]{0.2,0.3,0.5,0.35,0.8,0.3}));
    s2.strokes.add(new EditEngine.Stroke(true,0.05,new double[]{0.3,0.6,0.7,0.65}));
    EditEngine.Img vis=EditEngine.apply(new EditEngine.Img(grad.clone(),W,H),s2);
    BufferedImage bi=new BufferedImage(vis.w,vis.h,BufferedImage.TYPE_INT_RGB); bi.setRGB(0,0,vis.w,vis.h,vis.px,0,vis.w);
    File out=new File(outDir,"edit-engine-sample.png"); ImageIO.write(bi,"png",out);
    ok(out.length()>1000,"sample PNG written "+out);

    // ---------- 문서·캡처 분류 ----------
    ok(DocClassifier.classify("Screenshots","Pictures/Screenshots/","Screenshot_20261203.png","image/png",1080,2340,false)==1,"cls: Screenshots folder -> capture");
    ok(DocClassifier.classify("Pictures","Pictures/","Screenshot_x.jpg","image/jpeg",1080,2340,false)==1,"cls: screenshot name -> capture");
    ok(DocClassifier.classify("스크린샷","DCIM/스크린샷/","a.jpg","image/jpeg",1,1,false)==1,"cls: korean screenshot folder");
    ok(DocClassifier.classify("Documents","Documents/","IMG_1.jpg","image/jpeg",1000,1000,false)==2,"cls: Documents folder -> doc");
    ok(DocClassifier.classify("Camera","DCIM/Camera/","receipt_0912.jpg","image/jpeg",3000,4000,false)==2,"cls: receipt name -> doc");
    ok(DocClassifier.classify("Pictures","Pictures/","영수증_마트.jpg","image/jpeg",3000,4000,false)==2,"cls: 영수증 name -> doc");
    ok(DocClassifier.classify("CamScanner","Pictures/CamScanner/","x.jpg","image/jpeg",2480,3508,false)==2,"cls: scanner app folder -> doc");
    ok(DocClassifier.classify("Download","Download/","file.jpg","image/jpeg",2480,3508,false)==2,"cls: A4 in Download -> doc");
    ok(DocClassifier.classify("Camera","DCIM/Camera/","20261203_101010.jpg","image/jpeg",3000,4000,false)==0,"cls: camera photo -> normal");
    ok(DocClassifier.classify("Camera","DCIM/Camera/","20261203_101010.jpg","image/jpeg",2480,3508,false)==0,"cls: camera A4-ish -> normal");
    ok(DocClassifier.classify("Pictures","Pictures/","long.png","image/png",1080,2400,false)==1,"cls: tall PNG -> capture");
    ok(DocClassifier.classify("Screenshots","Pictures/Screenshots/","Screenshot.mp4","video/mp4",1080,2400,true)==0,"cls: video excluded");
    ok(DocClassifier.classify(null,null,null,null,0,0,false)==0,"cls: nulls safe");

    // ---------- 메모·즐겨찾기 저장 ----------
    File nf=File.createTempFile("nvnotes",".tsv"); nf.delete();
    NoteStore ns=new NoteStore(nf);
    ok(ns.setFav(11,true),"notes: setFav saved");
    ns.setMemo(12,"  관리비 영수증\t11월\n확인  ");
    ns.setDoc(13,1); ns.setDoc(14,0);
    ns.setMemo(15,"백슬래시 \\ 와 \"따옴표\"");
    NoteStore re=new NoteStore(nf);
    ok(re.get(11).fav,"notes: fav persists");
    ok("관리비 영수증 11월 확인".equals(re.get(12).memo),"notes: memo one line & trimmed -> '"+re.get(12).memo+"'");
    ok(re.get(13).doc==1&&re.get(14).doc==0,"notes: doc override persists");
    ok("백슬래시 \\ 와 \"따옴표\"".equals(re.get(15).memo),"notes: escaping round-trip");
    StringBuilder longM=new StringBuilder(); for(int i=0;i<120;i++) longM.append("가");
    ns.setMemo(16,longM.toString()); ok(ns.get(16).memo.length()==80,"notes: memo capped at 80");
    ns.setFav(11,false); ns.setMemo(12,""); NoteStore re2=new NoteStore(nf);
    ok(!re2.map.containsKey(11L)&&!re2.map.containsKey(12L),"notes: cleared entries removed from file");
    ok(!new File(nf.getPath()+".tmp").exists(),"notes: no temp file left");
    nf.delete();

    System.out.println("\nRESULT "+pass+"/"+(pass+fail)+(fail>0?" FAILED: "+fails:" all passed"));
    System.exit(fail>0?1:0);
  }
}
