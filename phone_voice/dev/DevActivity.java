package vn.e07.voice;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import vn.e07.voice.offline.DmaRuntime;

/** Local inference workbench. Predictions are displayed, never dispatched. */
public final class DevActivity extends Activity {
    private static final String SHA = "dc2a6faa5282cb42298be21867750f5065014c74eed89594e97f1b50adab721c";
    private static final long SIZE = 1081935872L;
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout panel;
    private TextView status;
    private Button pick, run, send;
    private EditText endpoint, model, key, prompt;

    private TextView label(String text, int size) {
        TextView v = new TextView(this);
        v.setTextSize(size); v.setText(text); v.setPadding(0, 18, 0, 12);
        panel.addView(v); return v;
    }
    private EditText input(String hint) {
        EditText v = new EditText(this);
        v.setHint(hint); v.setSingleLine(); v.setSaveEnabled(false);
        panel.addView(v); return v;
    }
    private Button button(String title) {
        Button v = new Button(this);
        v.setText(title); v.setAllCaps(false); panel.addView(v); return v;
    }
    private File weights() { return new File(getFilesDir(), "weights.bin"); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(20 * getResources().getDisplayMetrics().density);
        panel.setPadding(p,p,p,p); scroll.addView(panel); setContentView(scroll);
        label("PFIT Mobile Dev", 26);
        label("DMA-2B  ·  Trên thiết bị", 19);
        label("Mẫu ngoại tuyến “Mở Chrome” có 4 biểu tượng giả lập. Chrome ở vị trí 2. Chỉ hiển thị dự đoán.", 15);
        pick = button("Chọn weights.bin · Q4_0");
        run = button("Chạy DMA trên CPU");
        status = label(weights().isFile() ? "Đã nạp Q4_0." : "Chưa nạp trọng số.", 16);
        run.setEnabled(weights().isFile());
        pick.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1));
        run.setOnClickListener(v -> task("Đang suy luận trên thiết bị…", this::infer));
        label("LLM  ·  Tùy chọn", 19);
        label("Chỉ gửi câu hỏi và khóa tới máy chủ HTTPS bạn nhập khi bấm Gửi. Không gửi màn hình hay trọng số. Khóa chỉ dùng trong phiên này.", 15);
        endpoint = input("https://…/v1/chat/completions");
        model = input("Tên mô hình");
        key = input("API key");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        prompt = input("Câu hỏi cho LLM");
        send = button("Gửi câu hỏi tới LLM");
        send.setOnClickListener(v -> {
            String url = endpoint.getText().toString().trim(), name = model.getText().toString().trim();
            String token = key.getText().toString().trim(), text = prompt.getText().toString().trim();
            if (!url.startsWith("https://") || name.isEmpty() || token.isEmpty() || text.isEmpty()) {
                status.setText("Cần URL HTTPS, tên mô hình, khóa và câu hỏi."); return;
            }
            task("Đang chờ LLM…", () -> chat(url, name, token, text));
        });
    }

    private void task(String message, Callable<String> action) {
        status.setText(message);
        pick.setEnabled(false); run.setEnabled(false); send.setEnabled(false);
        worker.execute(() -> {
            String result;
            try { result = action.call(); }
            catch (Exception e) { result = "Lỗi " + e.getClass().getSimpleName() +
                (e instanceof UserError ? " · " + e.getMessage() : " · Kiểm tra cấu hình và dung lượng."); }
            final String display = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                status.setText(display); pick.setEnabled(true); send.setEnabled(true);
                run.setEnabled(weights().isFile());
            });
        });
    }
    static class UserError extends IOException { UserError(String text) { super(text); } }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != 1 || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        task("Đang sao chép và kiểm tra SHA-256…", () -> {
            Path tmp = getFilesDir().toPath().resolve("weights.part");
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                long count = 0;
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = Files.newOutputStream(tmp)) {
                    byte[] buf = new byte[262144];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        count += n;
                        if (count > SIZE) throw new UserError("Tệp quá lớn. Chọn weights.bin Q4_0.");
                        md.update(buf,0,n); out.write(buf,0,n);
                    }
                }
                StringBuilder sha = new StringBuilder();
                for (byte b : md.digest()) sha.append(String.format(Locale.ROOT,"%02x", b & 255));
                if (count != SIZE || !SHA.contentEquals(sha)) throw new UserError("Sai trọng số Q4_0 hoặc tệp bị hỏng.");
                Files.move(tmp, weights().toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return "Đã xác minh và lưu Q4_0 trong ứng dụng.";
            } finally { Files.deleteIfExists(tmp); }
        });
    }

    private String infer() throws Exception {
        Path dir = getFilesDir().toPath();
        for (String file : new String[]{"index","compact-guided.input","compact-guided.head"}) {
            try (InputStream in = getAssets().open(file)) {
                Files.copy(in, dir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        long start = android.os.SystemClock.elapsedRealtime();
        Path output = dir.resolve("sample.hidden");
        Files.deleteIfExists(output);
        try (DmaRuntime runtime = new DmaRuntime(dir)) {
            runtime.infer(dir.resolve("compact-guided.input"), output, false).get();
        }
        DmaDecoder.Result r = DmaDecoder.decode(dir.resolve("compact-guided.head").toFile(), output.toFile());
        return String.format(Locale.ROOT, "DMA · %s → %s · %.1f giây", r.action, r.target,
            (android.os.SystemClock.elapsedRealtime()-start)/1000.0);
    }

    private static String chat(String endpoint, String model, String token, String text) throws Exception {
        URL url = new URL(endpoint);
        if (!"https".equals(url.getProtocol()) || url.getUserInfo()!=null) throw new UserError("URL HTTPS không hợp lệ.");
        HttpsURLConnection c = (HttpsURLConnection)url.openConnection();
        try {
            c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(60000);
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Content-Type", "application/json");
            JSONObject body = new JSONObject().put("model", model).put("messages", new JSONArray()
                .put(new JSONObject().put("role","user").put("content",text)));
            try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            if (code != 200) throw new UserError("HTTP " + code);
            try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder response = new StringBuilder(); String line;
                while ((line = in.readLine()) != null) {
                    if (response.length()+line.length()>1048576) throw new UserError("Phản hồi quá lớn");
                    response.append(line);
                }
                return new JSONObject(response.toString()).getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content");
            }
        } finally { c.disconnect(); }
    }
}
