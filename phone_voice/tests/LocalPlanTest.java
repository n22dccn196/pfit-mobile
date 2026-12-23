package vn.e07.voice;
import java.util.*;

public class LocalPlanTest {
    public static void main(String[] args) {
        List<String> apps = Arrays.asList("a = Đồng hồ", "a = Clock", "b = Chess Clock");
        assert LocalPlan.launch("Mở cho tôi ứng dụng dong ho", apps).equals("a");
        assert LocalPlan.launch("Bật Clock lên nhé", apps).equals("a");
        assert LocalPlan.launch("Đừng mở Clock", apps) == null;
        assert LocalPlan.launch("Mở Clock rồi đặt báo thức", apps) == null;
        assert LocalPlan.launch("Mở Clock", Arrays.asList("a = Clock", "b = Clock")) == null;
        String goal = "Tôi muốn đi xe máy từ Chợ Bến Thành tới Dinh Độc Lập, chỉ đường giúp tôi";
        String saved = LocalPlan.template(goal, "Chợ Bến Thành", "Dinh Độc Lập");
        assert saved != null && !saved.contains("Chợ");
        assert LocalPlan.template(goal, "Hà Nội", "Dinh Độc Lập") == null;
        LocalPlan.Route replay = LocalPlan.recall(goal.replace("Chợ Bến Thành", "Hồ Con Rùa"), saved);
        assert replay.from.equals("Hồ Con Rùa") && replay.mode.equals("two-wheeler");
        assert LocalPlan.recall("Đừng " + goal, saved) == null;
        assert LocalPlan.routeMode(goal + " rồi tạo lịch") == null;
        LocalPlan.Route route = LocalPlan.route("Chỉ đường từ Chợ Bến Thành đến Dinh Độc Lập bằng xe máy.");
        assert route.from.equals("Chợ Bến Thành") && route.to.equals("Dinh Độc Lập");
        assert route.mode.equals("two-wheeler");
        assert LocalPlan.route("Tìm đường đi bộ từ A đến B").mode.equals("walking");
        assert LocalPlan.route("Tìm đường từ A đến B rồi đặt báo thức") == null;
        assert LocalPlan.route("Tìm đường từ A đến B bằng tàu hỏa") == null;
        assert LocalPlan.route("Không tìm đường từ A đến B") == null;
    }
}
