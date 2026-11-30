package kr.newniverse.phone;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.ArrayList;

/** 캡처한 사진 위에 그리기(펜)·화살표·동그라미·가리기(블러)를 그림. 되돌리기 가능 */
final class ShareDrawView extends View {
  static final int ARROW=1, CIRCLE=2, BLUR=3, PEN=4;
  static final int COLOR=ShareUi.A1;
  Bitmap base, work;
  final ArrayList<Op> ops=new ArrayList<>();
  int tool=ARROW;
  float x0,y0,x1,y1; boolean drag;
  final Path preview=new Path();
  final RectF img=new RectF();
  final Paint fit=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
  final Paint dim=new Paint();
  interface Listener{ void onChanged(); }
  Listener listener;

  ShareDrawView(Context c){ super(c); setBackgroundColor(0xFF000000); dim.setColor(0x66000000); setClickable(true); }

  void setBitmap(Bitmap b){
    recycle();
    base=b==null?null:ShareLogic.mutableCopy(b);
    ops.clear(); drag=false; rebuild(); requestLayout(); invalidate();
  }
  Bitmap result(){ rebuild(); return work; }
  boolean canUndo(){ return !ops.isEmpty(); }
  void undo(){ if(ops.isEmpty()) return; ops.remove(ops.size()-1); rebuild(); invalidate(); if(listener!=null) listener.onChanged(); }
  void setTool(int t){ tool=t; drag=false; invalidate(); }

  private void recycle(){
    if(work!=null&&work!=base&&!work.isRecycled()) work.recycle();
    if(base!=null&&!base.isRecycled()) base.recycle();
    work=null; base=null;
  }
  @Override protected void onDetachedFromWindow(){ recycle(); super.onDetachedFromWindow(); }

  private void rebuild(){
    if(base==null||base.isRecycled()){ work=null; return; }
    if(work==null||work.getWidth()!=base.getWidth()||work.getHeight()!=base.getHeight()){
      if(work!=null&&work!=base&&!work.isRecycled()) work.recycle();
      work=Bitmap.createBitmap(base.getWidth(),base.getHeight(),Bitmap.Config.ARGB_8888);
    }
    Canvas c=new Canvas(work); c.drawBitmap(base,0,0,null);
    for(Op op:ops) op.apply(work,c);
  }

  private void layoutImg(){
    img.setEmpty();
    if(base==null) return;
    float vw=getWidth(),vh=getHeight(); if(vw<=0||vh<=0) return;
    float bw=base.getWidth(),bh=base.getHeight();
    float s=Math.min(vw/bw,vh/bh);
    float dw=bw*s,dh=bh*s;
    img.set((vw-dw)/2f,(vh-dh)/2f,(vw+dw)/2f,(vh+dh)/2f);
  }
  private float toX(float x){ return (x-img.left)/img.width()*base.getWidth(); }
  private float toY(float y){ return (y-img.top)/img.height()*base.getHeight(); }

  @Override protected void onDraw(Canvas c){
    layoutImg();
    c.drawColor(ShareUi.BG);
    if(work==null||img.isEmpty()) return;
    c.drawBitmap(work,null,img,fit);
    if(drag&&base!=null){
      float s=img.width()/base.getWidth();
      float st=ShareLogic.strokeFor(base)*s;
      if(tool==BLUR){
        RectF r=new RectF(x0,y0,x1,y1); r.sort();
        c.drawRect(r,dim);
        Paint p=ShareLogic.strokePaint(Math.max(2,st*0.6f),ShareUi.A1); p.setPathEffect(new DashPathEffect(new float[]{12,10},0));
        c.drawRect(r,p);
      } else if(tool==CIRCLE){
        RectF r=new RectF(x0,y0,x1,y1); r.sort();
        ShareLogic.drawCircle(c,r,st,COLOR);
      } else if(tool==PEN){
        if(!preview.isEmpty()) c.drawPath(preview,ShareLogic.strokePaint(st,COLOR));
      } else {
        ShareLogic.drawArrow(c,x0,y0,x1,y1,st,COLOR);
      }
    }
  }

  @Override public boolean onTouchEvent(MotionEvent e){
    if(base==null||img.isEmpty()) return false;
    float x=e.getX(),y=e.getY();
    int act=e.getActionMasked();
    if(act==MotionEvent.ACTION_DOWN){
      if(!img.contains(x,y)) return false;
      x0=x1=x; y0=y1=y; drag=true; preview.reset();
      if(tool==PEN){ preview.moveTo(x,y); preview.lineTo(x+0.1f,y); }
      getParent().requestDisallowInterceptTouchEvent(true); invalidate(); return true;
    }
    if(!drag) return false;
    if(act==MotionEvent.ACTION_MOVE){
      x1=x; y1=y;
      if(tool==PEN) preview.lineTo(x,y);
      invalidate(); return true;
    }
    if(act==MotionEvent.ACTION_UP||act==MotionEvent.ACTION_CANCEL){
      if(act==MotionEvent.ACTION_UP) commit();
      drag=false; preview.reset(); invalidate(); return true;
    }
    return false;
  }

  private void commit(){
    float min=Math.max(24,ShareLogic.strokeFor(base)*2);
    float dx=x1-x0,dy=y1-y0;
    Op op;
    if(tool==PEN){
      Path bp=pathToBitmap();
      if(bp==null||bp.isEmpty()) return;
      op=new PenOp(bp);
    } else if(tool==BLUR){
      RectF r=new RectF(toX(x0),toY(y0),toX(x1),toY(y1)); r.sort();
      if(r.width()<8||r.height()<8) return;
      Rect ir=new Rect(); r.roundOut(ir);
      op=new BlurOp(ir);
    } else if(tool==CIRCLE){
      if(Math.hypot(dx,dy)<min) return;
      RectF r=new RectF(toX(x0),toY(y0),toX(x1),toY(y1)); r.sort();
      if(r.width()<8||r.height()<8) return;
      op=new CircleOp(r);
    } else {
      if(Math.hypot(dx,dy)<min) return;
      op=new ArrowOp(toX(x0),toY(y0),toX(x1),toY(y1));
    }
    ops.add(op); rebuild(); if(listener!=null) listener.onChanged();
  }

  private Path pathToBitmap(){
    if(preview.isEmpty()||img.width()<=0||img.height()<=0||base==null) return null;
    Path p=new Path(preview);
    Matrix m=new Matrix();
    m.setScale(base.getWidth()/img.width(), base.getHeight()/img.height());
    m.preTranslate(-img.left,-img.top);
    p.transform(m);
    return p;
  }

  interface Op{ void apply(Bitmap bmp,Canvas c); }
  static final class ArrowOp implements Op {
    final float x0,y0,x1,y1; ArrowOp(float a,float b,float c,float d){ x0=a;y0=b;x1=c;y1=d; }
    public void apply(Bitmap bmp,Canvas c){ ShareLogic.drawArrow(c,x0,y0,x1,y1,ShareLogic.strokeFor(bmp),COLOR); }
  }
  static final class CircleOp implements Op {
    final RectF r; CircleOp(RectF r){ this.r=new RectF(r); }
    public void apply(Bitmap bmp,Canvas c){ ShareLogic.drawCircle(c,r,ShareLogic.strokeFor(bmp),COLOR); }
  }
  static final class BlurOp implements Op {
    final Rect r; BlurOp(Rect r){ this.r=new Rect(r); }
    public void apply(Bitmap bmp,Canvas c){ ShareLogic.blurRect(bmp,new Rect(r)); }
  }
  static final class PenOp implements Op {
    final Path path; PenOp(Path p){ this.path=new Path(p); }
    public void apply(Bitmap bmp,Canvas c){ c.drawPath(path,ShareLogic.strokePaint(ShareLogic.strokeFor(bmp),COLOR)); }
  }
}
