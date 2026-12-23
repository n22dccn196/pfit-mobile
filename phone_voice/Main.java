package vn.e07.voice;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;

import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.Date;
import java.text.DateFormat;

public class Main extends Activity {
    private LinearLayout page;
    private int tab;
    private SharedPreferences prefs;
    private static final String[] TABS={"Trợ lý","Lịch sử","Cài đặt","Dev"};

    static void log(Context c,String status) {
        SharedPreferences store=c.getSharedPreferences("ui",0);
        String time=DateFormat.getDateTimeInstance().format(new Date());
        String[] entries=store.getString("history","").split("\n");
        StringBuilder history=new StringBuilder(time+"  ·  "+status);
        for(int i=0;i<Math.min(29,entries.length);i++)
            if(!entries[i].isEmpty())history.append("\n").append(entries[i]);
        store.edit().putString("history",history.toString()).apply();
    }

    protected void onResume(){
        super.onResume();
        prefs=getSharedPreferences("ui",0);
        draw();
    }
    private void label(String s,int size){
        TextView t=new TextView(this);
        t.setTextSize(size);t.setTextColor(Color.WHITE);
        t.setPadding(14,20,14,20);t.setText(s);page.addView(t);
    }
    private Button action(String title,Runnable fn){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);
        b.setOnClickListener(v->fn.run());return b;
    }
    private void draw(){
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff11132b);
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24,32,24,40);scroll.addView(page);
        TextView title=new TextView(this);
        title.setText("PFIT   /   DMA Plan");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.orbit,0,0,0);
        title.setCompoundDrawablePadding(Math.round(12*getResources().getDisplayMetrics().density));
        title.setPadding(14,20,14,20);
        page.addView(title);
        LinearLayout nav=new LinearLayout(this);page.addView(nav);
        for(int n=0;n<TABS.length;n++){
            int k=n;
            Button b=action(TABS[k],()->{tab=k;draw();});
            b.setTextSize(13);b.setPadding(0,0,0,0);b.setEnabled(tab!=k);
            nav.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        }
        boolean overlay=PhoneService.current!=null && prefs.getBoolean("enabled",true);
        boolean ready=PhoneService.current!=null;
        if(tab==0||tab==2){
            label("Hiển thị nổi "+(overlay?"✓":"· chưa bật")+"     Trợ năng "+(ready?"✓":"· chưa bật"),16);
            label("Khi chạy, ứng dụng gửi yêu cầu, danh sách ứng dụng, ảnh cửa sổ và cây giao diện đến máy chủ DMA Plan riêng. Chạm để hủy. Sau đó chỉ đếm thay đổi cửa sổ trên máy.",15);
            if(!ready||tab==2)page.addView(action("Trợ năng • PFIT Mobile",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
            if(ready)page.addView(action("Mở trợ lý",()->{
                moveTaskToBack(true);
                if(PhoneService.current!=null)PhoneService.current.assistant.open();
            }));
            if(tab==2){
                label("Nhấn giữ nút nổi để đổi vị trí. Mở trợ lý để bật lại tự khởi động.",15);
                page.addView(action("Tắt trợ lý và tự khởi động",()->{
                    prefs.edit().putBoolean("enabled",false).apply();
                    if(PhoneService.current!=null)PhoneService.current.assistant.disable();
                    draw();
                }));
            }
        }else if(tab==1){
            label(prefs.getString("history","Chưa có nhiệm vụ"),16);
            page.addView(action("Xóa lịch sử",()->{prefs.edit().remove("history").apply();draw();}));
        }else{
            label("DMA Plan  ·  "+Config.URL,16);
            label(ready?"Dịch vụ đã kết nối":"Chưa có dịch vụ Trợ năng",16);
            label("Thay đổi cửa sổ cục bộ sau tiếp quản: "+(ready?PhoneService.current.observedChanges():0),15);
            page.addView(action("Làm mới",this::draw));
        }
        setContentView(scroll);
    }
}
