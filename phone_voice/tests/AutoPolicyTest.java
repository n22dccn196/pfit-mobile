package vn.e07.voice;

public class AutoPolicyTest {
    public static void main(String[] args) {
        assert AutoPolicy.autoApprove(true, "low_confidence");
        assert AutoPolicy.autoApprove(true, "sensitive");
        assert !AutoPolicy.autoApprove(false, "low_confidence");
        assert !AutoPolicy.autoApprove(false, "sensitive");
        assert !AutoPolicy.autoApprove(true, "question");
        assert !AutoPolicy.autoApprove(true, "");
        assert AutoPolicy.calculation("MỞ MÁY TÍNH");
        assert AutoPolicy.calculation("4 + 3");
        assert !AutoPolicy.calculation("Mở YouTube");
        assert AutoPolicy.equalsKey("Tính toán");
        assert !AutoPolicy.equalsKey("Xóa");
        assert !AutoPolicy.automatic(AutoPolicy.CALC, "tap", "Xóa lịch sử", "", false, false, false);
        String maps = AutoPolicy.MAPS;
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Lofi - 3 phút - mua","",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Hướng dẫn mua máy tính - 3 phút - Kênh","",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Mua ngay - 3 phút - Kênh","",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Lofi - 3 phút - mua","purchase_button",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","FrameLayout",AutoPolicy.VIDEO + ":id/skip_ad_button",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","1 A.M Study Session",AutoPolicy.VIDEO + ":id/title",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Đóng",AutoPolicy.VIDEO + ":id/close_button",true);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","android.view.ViewGroup","com.google.android.youtube:id/watch_while_time_bar_view_overlay",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Đóng bảng quảng cáo","",false);
        String result = "1 A.M Study Session 📚 [lofi hip hop] - 1 tiếng, 1 phút, 14 giây - Lofi Girl";
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap",result,"",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa " + result,"",false);
        assert !AutoPolicy.navigation(maps,"tap",result,"",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa","com.google.android.youtube:id/search_edit_text_clear",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa","delete_video",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa","",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa lịch sử","search_edit_text_clear",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Tổng hợp - Lofi Music - YouTube tuyển chọn - 50 video","",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Xóa - 50 video","",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Đóng","",false);
        assert !AutoPolicy.navigation(AutoPolicy.VIDEO,"tap","Đóng tài khoản","",false);
        assert AutoPolicy.navigation(AutoPolicy.VIDEO,"type","EditText Tìm kiếm trên YouTube","",false);
        assert AutoPolicy.navigation(maps,"tap","Tìm kiếm trên Google Maps","",false);
        assert !AutoPolicy.navigation(maps,"tap","Gọi","search_result",false);
        assert !AutoPolicy.navigation(maps,"tap","Thanh toán","search_result",false);
        assert !AutoPolicy.navigation(maps,"tap","Search","",true);
        assert AutoPolicy.automatic(maps,"tap","Tìm kiếm ở đây","",false,false,false);
        assert AutoPolicy.automatic(maps,"type","","x:id/search_box_edit_text",true,false,false);
        assert AutoPolicy.automatic(maps,"enter","abc","",true,false,true);
        assert !AutoPolicy.automatic(maps,"enter","abc","",true,false,false);
        assert !AutoPolicy.automatic(maps,"tap","Gửi","search",false,false,false);
        assert !AutoPolicy.automatic("private.app","tap","Search","search",false,false,false);
        assert !AutoPolicy.automatic(AutoPolicy.SETTINGS,"tap","Wi-Fi","",false,true,false);
        assert !AutoPolicy.automatic(AutoPolicy.VIDEO,"tap","Đăng ký","",false,false,false);
        assert AutoPolicy.automatic(AutoPolicy.CALC,"tap","Xóa","",false,false,false);
        assert !AutoPolicy.automatic(maps,"tap","Xóa","",false,false,false);
    }
}
