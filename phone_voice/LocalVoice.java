package vn.e07.voice;

import android.content.res.AssetManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import com.k2fsa.sherpa.onnx.*;
import java.util.Arrays;

final class LocalVoice {
    private static final int RATE = 16000;
    private final OfflineRecognizer engine;

    LocalVoice(AssetManager assets) {
        OfflineTransducerModelConfig files = new OfflineTransducerModelConfig();
        files.setEncoder("encoder.int8.onnx");
        files.setDecoder("decoder.onnx");
        files.setJoiner("joiner.int8.onnx");
        OfflineRecognizerConfig config = new OfflineRecognizerConfig();
        OfflineModelConfig model = config.getModelConfig();
        model.setTransducer(files);
        model.setTokens("tokens.txt");
        model.setNumThreads(2);
        engine = new OfflineRecognizer(assets, config);
    }

    static final class Capture {
        volatile boolean stop;
        float[] record(AssetManager assets, Runnable started) {
            VadModelConfig config = new VadModelConfig();
            config.setSampleRate(RATE);
            SileroVadModelConfig silero = config.getSileroVadModelConfig();
            silero.setModel("silero_vad.onnx");
            silero.setWindowSize(512);
            silero.setMinSpeechDuration(0.25f);
            silero.setMinSilenceDuration(1.2f);
            silero.setMaxSpeechDuration(35f);
            Vad vad = new Vad(assets, config);
            try { return listen(vad, started); } finally { vad.release(); }
        }

        private float[] listen(Vad vad, Runnable started) {
            int mono = AudioFormat.CHANNEL_IN_MONO;
            int pcm = AudioFormat.ENCODING_PCM_16BIT;
            int bytes = AudioRecord.getMinBufferSize(RATE, mono, pcm);
            if (bytes <= 0) throw new IllegalStateException();
            AudioRecord mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                RATE, mono, pcm, Math.max(bytes * 2, 8192));
            try {
                if (stop) return new float[0];
                mic.startRecording();
                if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException();
                started.run();
                short[] block = new short[512];
                float[] audio = new float[30 * RATE];
                float[] frame = new float[block.length];
                boolean heard = false;
                int used = 0;
                while (!stop && used < audio.length) {
                    int n = mic.read(block, 0, Math.min(block.length, audio.length - used));
                    if (n <= 0) throw new IllegalStateException();
                    for (int i = 0; i < n; i++) {
                        audio[used] = frame[used % frame.length] = block[i] / 32768f;
                        if (++used % frame.length != 0) continue;
                        vad.acceptWaveform(frame);
                        if (!vad.empty() && !stop) return Arrays.copyOf(audio, used);
                        heard |= vad.isSpeechDetected();
                        if (!heard && used >= 8 * RATE) return new float[0];
                    }
                }
                // Never execute a cancelled or truncated utterance.
                return new float[0];
            } finally {
                mic.release();
            }
        }
    }

    String decode(float[] audio) {
        if (audio.length < RATE / 4) return "";
        OfflineStream stream = engine.createStream();
        try {
            stream.acceptWaveform(audio, RATE);
            engine.decode(stream);
            return engine.getResult(stream).getText().trim();
        } finally {
            stream.release();
        }
    }

    void close() { engine.release(); }
}
