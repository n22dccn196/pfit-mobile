package vn.e07.voice;

import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

/** Offline retrieval only. Scores cannot authorize a write or supply missing parameters. */
public final class GuideSearch {
    private static final Pattern NEGATED = Pattern.compile("(?iu)\\b(đừng|khoan|không|hủy|huỷ|thôi)\\b");

    static boolean compatible(String id, String s) {
        if (NEGATED.matcher(s).find()) return false;
        boolean note = s.contains("ghi chú");
        boolean alarm = s.contains("báo thức") || s.contains("đặt chuông") || s.contains("đánh thức");
        boolean route = s.contains("đường") || s.contains("tuyến");
        boolean launch = s.startsWith("mở ") || s.startsWith("khởi chạy ");
        if (s.contains("chế độ máy bay") || s.contains("rồi vào mục")) return false;
        switch (id) {
            case "compound.alarm_note":
            case "compound.note_alarm": return note && alarm && !route;
            case "compound.route_note": return note && route && !alarm;
            case "notes.create": return note && !alarm && !route;
            case "alarm.create": return alarm && !note && !route && !launch;
            case "app.launch": return launch && !alarm && !note && !route;
            case "route.show": return route && !alarm && !note;
            case "reminder.create": return s.contains("nhắc") && !alarm && !note && !route;
            default: return false;
        }
    }

    static double[] vector(String line) throws IOException {
        if (line == null) throw new EOFException();
        String[] columns = line.trim().split(" +");
        double[] v = new double[columns.length - 1];
        double sum = 0;
        for (int i = 0; i < v.length; i++) {
            v[i] = Double.parseDouble(columns[i+1]);
            sum += v[i] * v[i];
        }
        if (!Double.isFinite(sum) || sum <= 0) throw new IOException("invalid embedding");
        for (int i = 0; i < v.length; i++) v[i] /= Math.sqrt(sum);
        return v;
    }

    public static void main(String[] args) throws IOException {
        BufferedReader rows = new BufferedReader(new FileReader(args[0]));
        BufferedReader vectors = new BufferedReader(new FileReader(args[1]));
        Map<String,double[]> library = new LinkedHashMap<>();
        String row;
        while ((row = rows.readLine()) != null) {
            String[] c = row.split("\t", 3);
            double[] q = vector(vectors.readLine());
            if (c[0].equals("guide")) {
                library.put(c[1], q);
                continue;
            }
            String text = c[2].toLowerCase(Locale.ROOT);
            String first = "-", selected = "-";
            double best = -2, compatibleBest = -2;
            for (Map.Entry<String,double[]> e : library.entrySet()) {
                double[] v = e.getValue();
                if (q.length != v.length) throw new IOException("dimension mismatch");
                double score = 0;
                for (int i = 0; i < q.length; i++) score += q[i] * v[i];
                if (score > best) { first = e.getKey(); best = score; }
                if (score > compatibleBest && compatible(e.getKey(),text)) {
                    selected = e.getKey();
                    compatibleBest = score;
                }
            }
            CompoundPlan plan = CompoundPlan.parse(c[2], java.time.LocalDateTime.parse(args[2]));
            // A parsed order and explicit time take precedence over semantic proximity.
            if (plan != null && library.containsKey("compound.alarm_note")) selected = "compound.alarm_note";
            String detail = plan == null ? "-" : plan.alarm + "|" + plan.note;
            System.out.println(c[1] + "\t" + first + "\t" + selected + "\t" + detail);
        }
        if (vectors.readLine()!=null) throw new IOException("unexpected extra vector");
    }
}
