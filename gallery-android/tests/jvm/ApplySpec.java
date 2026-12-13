package kr.newniverse.gallery;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** 화면(index.html)이 만든 편집 설명(JSON)을 안드로이드와 같은 EditEngine으로 그려서 PNG로 저장해요(미리보기와 저장 결과 비교용). */
public class ApplySpec {
  public static void main(String[] a) throws Exception {
    BufferedImage in=ImageIO.read(new File(a[0]));
    String js=new String(Files.readAllBytes(new File(a[1]).toPath()),"UTF-8");
    EditEngine.Spec s=new EditEngine.Spec();
    s.rot=num(js,"\"rot\":(-?\\d+)").intValue();
    s.bright=num(js,"\"bright\":(-?\\d+)").intValue();
    Matcher c=Pattern.compile("\"crop\":\\[([^\\]]*)\\]").matcher(js);
    if(c.find()){ String[] v=c.group(1).split(","); s.cx=Double.parseDouble(v[0]); s.cy=Double.parseDouble(v[1]); s.cw=Double.parseDouble(v[2]); s.ch=Double.parseDouble(v[3]); }
    Matcher st=Pattern.compile("\\{\"b\":(\\d),\"r\":([\\d.eE-]+),\"p\":\\[([^\\]]*)\\]\\}").matcher(js);
    while(st.find()){ String[] v=st.group(3).split(","); double[] p=new double[v.length]; for(int i=0;i<v.length;i++) p[i]=Double.parseDouble(v[i]); s.strokes.add(new EditEngine.Stroke("1".equals(st.group(1)),Double.parseDouble(st.group(2)),p)); }
    int w=in.getWidth(), h=in.getHeight(); int[] px=in.getRGB(0,0,w,h,null,0,w);
    EditEngine.Img r=EditEngine.apply(new EditEngine.Img(px,w,h),s);
    BufferedImage o=new BufferedImage(r.w,r.h,BufferedImage.TYPE_INT_RGB); o.setRGB(0,0,r.w,r.h,r.px,0,r.w);
    ImageIO.write(o,"png",new File(a[2]));
    System.out.println("OK "+r.w+"x"+r.h+" strokes="+s.strokes.size());
  }
  static Double num(String js,String re){ Matcher m=Pattern.compile(re).matcher(js); return m.find()?Double.valueOf(m.group(1)):0.0; }
}
