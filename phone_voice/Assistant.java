package vn.e07.voice;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.provider.Settings;
import static android.view.WindowManager.LayoutParams.*;
final class Assistant extends ContextWrapper {
 final PhoneService service;
 final WindowManager wm;
 WindowManager.LayoutParams p;
 LinearLayout box;
 EditText input;
 int style, y=160, ink, accent;
 Edge edge;
 final SharedPreferences prefs;
 boolean expanded, debug, human;
 View touchGuard;
 final VoiceDraft draft=new VoiceDraft();
 Runnable approval;
 AgentSession.State state;
 final AgentSession.Listener listener = this::update;

 Assistant(PhoneService service) {
  super(service);
  this.service=service;
  prefs=getSharedPreferences("ui",0);
  style=prefs.getInt("standby",1);
  wm=getSystemService(WindowManager.class);
  PhoneService.session.attach(listener);
 }
 void open(){ draft.edit(human?"":draft.text());human=false; prefs.edit().putBoolean("enabled",true).apply(); expanded=true;render(); }
 void update(AgentSession.State next){
  boolean transition=state==null || state.running()!=next.running();
  boolean ended=state!=null&&state.running()&&!next.running();
  state=next;
  if(ended){
   human=next.phase==AgentSession.Phase.STOPPED;
   expanded=false;debug=false;input=null;draft.edit("");
   Main.log(this,human?"Đã hủy · Bạn điều khiển":"Đã hoàn thành");
  }else if(transition&&state.running()){
   human=false;service.changes=0;Main.log(this,"Bắt đầu DMA Plan");
  }
  if(!prefs.getBoolean("enabled",true)&&!state.running())return;
  if(transition || expanded || (state.running()&&state.phase==AgentSession.Phase.WAITING))render(); else updateEdge();
 }
 void rotated(){
  if(root!=null||state.running())render();
 }
 void recognized(long turn,String text){
  if(!state.running() && draft.finish(turn,text) && prefs.getBoolean("enabled",true)){
   if(text!=null && !text.trim().isEmpty()){start(text.trim());return;}
   expanded=true;
   render();
  }
 }
 void close(){
  PhoneService.session.detach(listener);
  clearGuard();clearEdge();remove();
 }
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 GradientDrawable bg(int a,int b,int r){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});g.setCornerRadius(dp(r));return g;}
 TextView text(String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(8),dp(6),dp(8),dp(6));return t;
 }
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(17);box.addView(l,-1,-2);return l;}
 void btn(LinearLayout l,String s,boolean hot,Runnable action){
  TextView t=text(s,14,hot?Color.WHITE:ink);t.setGravity(17);t.setMinHeight(dp(46));t.setTypeface(Typeface.DEFAULT_BOLD);
  t.setBackground(bg(hot?accent:0x16788cba,hot?accent:0x16788cba,24));t.setOnClickListener(v->action.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),dp(4),dp(2),dp(4));l.addView(t,lp);
 }
 void disable(){if(state.running())service.cancelTask();human=false;draft.edit("");input=null;prefs.edit().putBoolean("enabled",false).apply();clearGuard();clearEdge();remove();}
 void clearGuard(){
  if(touchGuard!=null){wm.removeViewImmediate(touchGuard);touchGuard=null;}
 }
 void syncGuard(){
  if(!state.running()||approval!=null){clearGuard();return;}
  if(touchGuard!=null)return;
  touchGuard=new View(this);
  touchGuard.setOnTouchListener((v,event)->{
   if(event.getActionMasked()==MotionEvent.ACTION_DOWN&&state.running())service.cancelTask();
   return true;
  });
  WindowManager.LayoutParams guard=new WindowManager.LayoutParams(-1,-1,TYPE_ACCESSIBILITY_OVERLAY,
     FLAG_NOT_FOCUSABLE|FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  guard.setTitle("PFITTakeOver");
  guard.setFitInsetsTypes(0);
  wm.addView(touchGuard,guard);
 }
 void clearEdge(){if(edge!=null){wm.removeViewImmediate(edge);edge=null;}}
 void updateEdge(){
  boolean active=state.running() && state.phase!=AgentSession.Phase.WAITING;
  syncGuard();
  if(!active&&!human&&(!expanded||state.running())){clearEdge();return;}
  if(edge!=null&&edge.running==active&&edge.human==human)return;
  clearEdge();edge=new Edge(this,active,human);
  WindowManager.LayoutParams frame=new WindowManager.LayoutParams(-1,-1,TYPE_ACCESSIBILITY_OVERLAY,FLAG_NOT_TOUCHABLE|FLAG_NOT_FOCUSABLE|FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  frame.alpha=.72f;
  if(Build.VERSION.SDK_INT>=30)frame.setFitInsetsTypes(0);
  wm.addView(edge,frame);
 }
 void hide(){debug=false;expanded=false;render();}
 void start(String s){
  if(s.isEmpty() || state.running())return;
  boolean continuous=getSharedPreferences("Main",0).getBoolean("continuous",true);
  hide();
  if(service.begin(s,continuous))draft.edit("");
  else open();
 }
 void remove(){if(root!=null){wm.removeViewImmediate(root);root=null;}}
 View root;
 void render(){
  if(input!=null){draft.edit(input.getText().toString());input=null;}
  remove();updateEdge();
  if(state.running()&&approval==null)return;
  ink=0xfff6f4ff;accent=0xff5553d9;
  boolean wide=getResources().getConfiguration().orientation==2; int width=Math.min(dp(wide&&debug?540:420),getResources().getDisplayMetrics().widthPixels-dp(18));
  p=new WindowManager.LayoutParams(expanded?width:dp(Marker.widths[style]),expanded?-2:dp(Marker.heights[style]),TYPE_ACCESSIBILITY_OVERLAY,expanded?(FLAG_NOT_TOUCH_MODAL|FLAG_WATCH_OUTSIDE_TOUCH|(state.running()?FLAG_NOT_FOCUSABLE:0)):FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
  p.setTitle(state.running() ? "PFITRunning" : expanded ? "PFITComposer" : "PFITIdle");
  p.gravity=expanded?Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL:(style==2?Gravity.CENTER_HORIZONTAL:style==1?Gravity.LEFT:Gravity.RIGHT)|Gravity.TOP;
  p.x=expanded||style==1||style==2?0:dp(10);p.y=expanded?dp(12):style==2?dp(6):y;p.softInputMode=SOFT_INPUT_ADJUST_RESIZE;
  if(!expanded){
   Marker marker=new Marker(this,style);root=marker;
   marker.setOnTouchListener(new View.OnTouchListener(){float down;int initial;boolean move;
    public boolean onTouch(View v,MotionEvent e){
     if(e.getAction()==0){down=e.getRawY();initial=y;move=false;}
     if(e.getAction()==2&&style!=2){move|=Math.abs(e.getRawY()-down)>dp(5);p.y=y=Math.max(0,Math.min(getResources().getDisplayMetrics().heightPixels-dp(110),initial+(int)(e.getRawY()-down)));wm.updateViewLayout(root,p);}
     if(e.getAction()==1&&!move){
      if(!human&&e.getEventTime()-e.getDownTime()>=ViewConfiguration.getLongPressTimeout())switchMarker();
      else{open();}
     }return true;}});
  }else{
   ScrollView scroll=new ScrollView(this){
    public boolean dispatchTouchEvent(MotionEvent e){
     if(e.getAction()==MotionEvent.ACTION_OUTSIDE){hide();return true;}
     return super.dispatchTouchEvent(e);
    }
   };
   root=scroll;
   box=new LinearLayout(this);
   box.setOrientation(1);
   box.setPadding(dp(6),dp(6),dp(6),dp(6));
   scroll.addView(box);
   GradientDrawable surface=bg(0xff22203f,0xff0d0f23,30);
   surface.setStroke(dp(1),0xff6863a2);
   scroll.setBackground(surface);
   if(debug||state.running()){
   LinearLayout head=row();
   btn(head,debug?"Trợ lý":"PFIT",false,()->{debug=!debug;render();});
   btn(head,"Thu gọn",false,this::hide);
   if(state.running())btn(head,"Dừng",true,service::cancelTask);
   if(!state.message.isEmpty())box.addView(text(state.message,16,ink));
   }
   if(debug){
    btn(row(),style==2?"Đổi sang thanh cạnh trái":"Đổi sang viên phía trên",false,this::switchMarker);
    if(!state.running()){
     SharedPreferences settings=getSharedPreferences("Main",0);
     CheckBox auto=new CheckBox(this);
     auto.setText("Tự chạy liên tục, không hỏi xác nhận");
     auto.setTextColor(ink);
     auto.setChecked(settings.getBoolean("continuous",true));
     auto.setOnCheckedChangeListener((v,value)->settings.edit().putBoolean("continuous",value).apply());
     box.addView(auto);
     btn(row(),"Tắt trợ lý nổi",false,this::disable);
    }
   }
   if(approval!=null)btn(row(),"Duyệt",true,()->{
    Runnable action=approval;
    approval=null;
    hide();
    if(action!=null)action.run();
   });
   if(!state.running())composer();
  }
  wm.addView(root,p);
 }
 void switchMarker(){
  style=style==2?1:2;
  prefs.edit().putInt("standby",style).apply();
  hide();
 }
 void composer(){
  LinearLayout bar=row();
  ImageButton menu=new ImageButton(this);
  menu.setImageResource(R.drawable.orbit);
  menu.setBackgroundColor(Color.TRANSPARENT);
  menu.setPadding(dp(6),dp(6),dp(6),dp(6));
  menu.setContentDescription("Developer Mode");
  menu.setOnClickListener(v->{debug=!debug;render();});
  bar.addView(menu,dp(48),dp(48));
  input=new EditText(this);
  input.setTextColor(ink);
  input.setHintTextColor(0xffbdbcd7);
  input.setTextSize(16);
  input.setBackground(null);
  input.setHint("Nhập yêu cầu…");
  input.setSingleLine();
  final EditText editor=input;
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
  input.setOnEditorActionListener((v,action,event)->{
   boolean send=action==android.view.inputmethod.EditorInfo.IME_ACTION_SEND;
   boolean enter=event!=null && event.getKeyCode()==KeyEvent.KEYCODE_ENTER
       && event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0;
   if(!send && !enter)return false;
   if(editor==input)start(editor.getText().toString().trim());
   return true;
  });
  bar.addView(input,new LinearLayout.LayoutParams(0,dp(48),1));
  ImageButton mic=new ImageButton(this);
  mic.setImageResource(R.drawable.mic);
  mic.setContentDescription("Nhập bằng giọng nói");
  mic.setBackground(bg(0xff7468ff,0xff4737be,24));
  mic.setOnClickListener(v->{
   if(editor!=input || state.running())return;
   draft.edit(editor.getText().toString());input=null;remove();clearEdge();
   startActivity(new Intent(this,Voice.class).putExtra("turn",draft.listen()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  });
  TextView send=text("↑",24,Color.WHITE);
  send.setGravity(Gravity.CENTER);
  send.setBackground(bg(0xff7468ff,0xff4737be,24));
  send.setContentDescription("Gửi");
  send.setOnClickListener(v->{if(editor==input)start(editor.getText().toString().trim());});
  bar.addView(mic,dp(48),dp(48));
  bar.addView(send,dp(48),dp(48));
  input.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(android.text.Editable e){}
   public void onTextChanged(CharSequence s,int a,int b,int c){
    boolean blank=s.toString().trim().isEmpty();
    mic.setVisibility(blank?View.VISIBLE:View.GONE);
    send.setVisibility(blank?View.GONE:View.VISIBLE);
   }
  });
  input.setText(draft.text());input.setSelection(input.length());
 }
}
