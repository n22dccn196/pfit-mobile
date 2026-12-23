package vn.e07.voice;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
class Edge extends View {
 final Paint paint=new Paint(1);
 final Matrix rotation=new Matrix();
 final boolean running,human;
 SweepGradient gradient;
 Edge(Context c,boolean active,boolean manual){super(c);human=manual;running=active;paint.setStyle(Paint.Style.STROKE);}
 protected void onSizeChanged(int w,int h,int oldW,int oldH){
  gradient=new SweepGradient(w/2f,h/2f,human?new int[]{0xffffbb42,0xffffdf80,0xffffbb42}:running?new int[]{0xff00bfaa,0xff66ffee,Color.WHITE,0xff008ab5,0xff00bfaa}:new int[]{0xff437aff,0xffa652ff,0xffff83d4,0xff72ddff,0xff437aff},null);
  paint.setShader(gradient);
 }
 protected void onDraw(Canvas c){
  float d=getResources().getDisplayMetrics().density;
  int period=running?2400:7600;
  rotation.setRotate(360f*(SystemClock.uptimeMillis()%period)/period,getWidth()/2f,getHeight()/2f);
  gradient.setLocalMatrix(rotation);
  for(int i=5;i>0;i--){
   paint.setStrokeWidth(d*(i==1?6:i*6));paint.setAlpha(i==1?255:100/i);
   c.drawRoundRect(0,0,getWidth(),getHeight(),18*d,18*d,paint);
  }
  postInvalidateDelayed(40);
 }
}
