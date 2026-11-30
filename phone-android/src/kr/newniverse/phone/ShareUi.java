package kr.newniverse.phone;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** v7 화면 보내기: 글래스 · 하늘색→보라 강조. 이모지·주황 없음 */
final class ShareUi {
  static final int BG=0xFF05040F, FG=0xFFF3F1FF, SUB=0x9EE2DEFF, DIM=0x61E2DEFF;
  static final int A1=0xFF6FD3FF, A2=0xFF8F6BFF, LINE=0x24FFFFFF, GLASS=0x13FFFFFF, GLASS2=0x1FFFFFFF;
  static final int RED=0xFFFF4D6D, ON_ACC=0xFF0A0820;

  static int dp(Context c,float d){ return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,d,c.getResources().getDisplayMetrics())); }

  static GradientDrawable accBg(float r){ GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{A1,A2}); g.setCornerRadius(r); return g; }
  static GradientDrawable glassBg(float r){ GradientDrawable g=new GradientDrawable(); g.setColor(GLASS); g.setStroke(Math.max(1,Math.round(r/22f)),LINE); g.setCornerRadius(r); return g; }
  static GradientDrawable glass2Bg(float r){ GradientDrawable g=new GradientDrawable(); g.setColor(GLASS2); g.setStroke(Math.max(1,Math.round(r/22f)),LINE); g.setCornerRadius(r); return g; }

  static TextView text(Context c,String s,float sp,int color,boolean bold){
    TextView t=new TextView(c); t.setText(s); t.setTextColor(color);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp); t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
    t.setIncludeFontPadding(false); return t;
  }
  static Button pill(Context c,String s,boolean accent){
    Button b=new Button(c); b.setText(s); b.setAllCaps(false);
    b.setTextSize(TypedValue.COMPLEX_UNIT_SP,17); b.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
    int h=dp(c,60); b.setMinHeight(h); b.setMinimumHeight(h);
    float r=dp(c,20);
    if(accent){ b.setBackground(accBg(r)); b.setTextColor(ON_ACC); }
    else { b.setBackground(glass2Bg(r)); b.setTextColor(FG); }
    b.setGravity(Gravity.CENTER); b.setStateListAnimator(null); b.setElevation(0);
    return b;
  }
}
