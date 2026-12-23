package vn.e07.voice;
import android.view.View;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;

class Marker extends View {
 final int style;
 static final int[] widths={56,32,116,68}, heights={56,92,40,68};
 final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 final int[] colors={0xff30faff,0xff6462ff,0xffff68dd,0xff8056ff,0xff30faff};
 Marker(Context c,int kind){super(c);style=kind;if(kind==0)setBackgroundResource(R.drawable.orbit);setContentDescription("Mở PFIT");}
 protected void onDraw(Canvas c){
  if(style==0)return;
  float w=getWidth(),h=getHeight();
  float phase=(SystemClock.uptimeMillis()%6000)/6000f;
  draw(c,paint,style,w,h,phase,colors);
  if(style==3)postInvalidateDelayed(75);
 }
 static void draw(Canvas c,Paint p,int kind,float w,float h,float phase,int[] colors){
  c.save();p.reset();p.setAntiAlias(true);
  float x=w/2,y=h/2;
  if(kind==1){
   c.translate(w,0);c.scale(-1,1);
   p.setColor(0xdd141939);c.drawRoundRect(.52f*w,0,1.5f*w,h,w/4,w/4,p);
   p.setShader(new LinearGradient(0,0,0,h,colors,null,Shader.TileMode.CLAMP));
   c.drawRoundRect(w*.69f,h*.14f,w*.85f,h*.86f,w*.08f,w*.08f,p);
  }else if(kind==2){
   p.setColor(0xff0b0c19);c.drawRoundRect(0,0,w,h,y,y,p);
   p.setShader(new LinearGradient(w*.15f,0,w*.85f,0,colors,null,Shader.TileMode.CLAMP));
   for(int i=0;i<13;i++){float a=w*(.2f+i*.05f),b=h*(.08f+.22f*Math.abs((float)Math.sin(i*.87)));
    c.drawRoundRect(a-h*.043f,y-b,a+h*.043f,y+b,h*.04f,h*.04f,p);}
  }else{
   p.setShader(new RadialGradient(x,y,x,0xcf9c82ff,0x009357ff,Shader.TileMode.CLAMP));c.drawCircle(x,y,x,p);
   c.rotate(phase*360,x,y);p.setShader(new SweepGradient(x,y,colors,null));c.drawCircle(x,y,x*.74f,p);
   p.setShader(new RadialGradient(x*.86f,y*.9f,x*.8f,new int[]{0xff161053,0xee301887,0x0076ffff},null,Shader.TileMode.CLAMP));c.drawCircle(x,y,x*.74f,p);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w*.026f);p.setShader(new SweepGradient(x,y,new int[]{Color.WHITE,0x0055ffff,0xffffffff},null));
   for(int i=0;i<3;i++){c.drawOval(x*.36f,y*.61f,x*1.64f,y*1.39f,p);c.rotate(60,x,y);}
  }c.restore();
 }
}
