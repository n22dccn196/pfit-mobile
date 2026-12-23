package vn.e07.voice;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Small deterministic guide front-end. Embedding ranking may be used after these safety gates. */
public final class GuideCatalog {
    private static final Pattern TIME = Pattern.compile("(?iu)(?:lúc | vào lúc )([0-2]?[0-9](?::[0-5][0-9]| giờ(?: [0-5]?[0-9] phút)?|h(?:[0-5][0-9])?)(?: sáng| chiều| tối)?)");
    private static final Pattern NEGATIVE = Pattern.compile("(?iu)\\b(đừng|không|khoan|hủy|huỷ|thôi)\\b");
    private GuideCatalog() {}
    public static final class Result {
        public final String guideId;
        public final Map<String,String> slots;
        public final List<String> missingSlots;
        private Result(String id, Map<String,String> values, String... required) {
            guideId=id; slots=Collections.unmodifiableMap(new LinkedHashMap<>(values));
            List<String> missing=new ArrayList<>();
            for(String k:required) if(!values.containsKey(k) || values.get(k).trim().isEmpty()) missing.add(k);
            missingSlots=Collections.unmodifiableList(missing);
        }
    }
    private static String norm(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT).trim(), Normalizer.Form.NFC).replaceAll("\\s+", " ");
    }
    public static Result select(String phrase) {
        if (phrase == null) return null;
        String s=norm(phrase);
        if (NEGATIVE.matcher(s).find() || s.matches(".*\\b(rồi|sau đó|đồng thời)\\b.*")) return null;
        Matcher tm=TIME.matcher(s);
        if (s.matches("^(đặt |tạo |báo )?báo thức.*")) {
            Map<String,String> v=new LinkedHashMap<>(); if(tm.find()) v.put("time",tm.group(1));
            return new Result("alarm.create",v,"time");
        }
        String text=null;
        Matcher m=Pattern.compile("(?iu)^(?:ghi chú|tạo ghi chú)(?::)? (.+?)(?: giúp tôi| giúp mình)?$").matcher(phrase.trim());
        if(m.matches()) text=m.group(1).trim();
        if(text!=null && !text.isEmpty()) return new Result("notes.create",Collections.singletonMap("text",text),"text");
        if (s.matches("^(?:tạo )?ghi chú$"))
            return new Result("notes.create", Collections.emptyMap(), "text");
        Matcher route = Pattern.compile("(?iu)^(?:chỉ đường|mở đường) đến (.+)$").matcher(phrase.trim());
        if (route.matches()) return new Result("route.show", Collections.singletonMap("destination", route.group(1)), "destination");
        return null;
    }

    /** Guide for the agent. The user's original goal stays authoritative. */
    public static String guidance(String phrase) {
        Result r = select(phrase);
        if (r == null || !r.missingSlots.isEmpty()) return "";
        String steps;
        switch (r.guideId) {
            case "alarm.create": steps = "Kiểm tra giờ, ngày và báo thức đã có trước khi đặt."; break;
            case "notes.create": steps = "Kiểm tra ghi chú đã có, giữ nguyên nội dung và xác minh sau khi lưu."; break;
            case "route.show": steps = "Kiểm tra điểm đến và phương tiện, xác minh tuyến đường hiển thị."; break;
            default: return "";
        }
        return steps + " Nếu giao diện thay đổi, quan sát lại. Không lặp thao tác ghi khi chưa rõ kết quả.";
    }
}
