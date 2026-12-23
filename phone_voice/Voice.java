package vn.e07.voice;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public final class Voice extends Activity {
    private final LocalVoice.Capture capture = new LocalVoice.Capture();
    private TextView status;
    private boolean recording;
    private String transcript;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        status = new TextView(this);
        status.setText("Đang mở micro…");
        status.setPadding(36, 24, 36, 24);
        setContentView(status);
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0) startListening();
        else requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 2);
    }

    private void startListening() {
        if (recording || isFinishing() || isDestroyed()) return;
        recording = true;
        new Thread(this::record, "ZipFormer").start();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        if (code == 2 && grants.length > 0 && grants[0] == 0) startListening();
        else {
            android.widget.Toast.makeText(this, "Cần quyền micro để nhập giọng nói.", 1).show();
            finish();
        }
    }

    private void record() {
        String text = null;
        try {
            float[] audio = capture.record(getAssets(), () -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setText("Đang nghe · Nói xong sẽ tự chạy");
            }));
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setText("Đang nhận dạng trên máy…");
            });
            if (audio.length > 0) {
                LocalVoice engine = new LocalVoice(getAssets());
                try { text = engine.decode(audio); } finally { engine.close(); }
            }
        } catch (RuntimeException | LinkageError error) {
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                android.widget.Toast.makeText(this,"Không thể dùng micro hoặc ZipFormer. Hãy thử lại.",1).show();
                finish();
            });
            return;
        }
        String result = text;
        runOnUiThread(() -> {
            if (isDestroyed() || isFinishing()) return;
            if (result == null || result.trim().isEmpty())
                android.widget.Toast.makeText(this,"Chưa nghe rõ. Hãy thử lại.",1).show();
            reply(result);
        });
    }

    private void reply(String text) {
        transcript = text;
        finish();
    }

    @Override protected void onStop() {
        if (recording) { capture.stop = true; finish(); }
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (isFinishing() && PhoneService.current != null) PhoneService.current.assistant.recognized(getIntent().getLongExtra("turn",0),transcript);
        super.onDestroy();
    }
}
