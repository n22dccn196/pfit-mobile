package vn.e07.voice;

import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.DataInputStream;

public final class DecodeTest extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        Bundle report = new Bundle();
        try (DataInputStream input = new DataInputStream(getContext().getAssets().open("sample.pcm"))) {
            float[] samples = new float[24800];
            for (int i = 0; i < samples.length; ++i)
                samples[i] = Short.reverseBytes(input.readShort()) / 32768f;
            long start = SystemClock.elapsedRealtime();
            LocalVoice voice = new LocalVoice(getTargetContext().getAssets());
            try {
                long ready = SystemClock.elapsedRealtime();
                report.putLong("loadMs", ready - start);
                for (int i = 0; i < 2; i++) {
                    start = SystemClock.elapsedRealtime();
                    String result = voice.decode(samples);
                    report.putLong("decodeMs" + i, SystemClock.elapsedRealtime() - start);
                    if (!"ÂM LƯỢNG TV GIẢM".equalsIgnoreCase(result))
                        throw new AssertionError(result);
                }
                report.putString("sample", "PASS");
            } finally {
                voice.close();
            }
        } catch (Throwable failure) {
            report.putString("error", failure.toString());
        }
        finish(0, report);
    }
}
