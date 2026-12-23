import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;
import org.pytorch.executorch.Module;
import org.pytorch.executorch.Tensor;
import org.pytorch.executorch.EValue;

public final class OperatorProbe {
    static float[] read(String name) throws Exception {
        byte[] raw = Files.readAllBytes(Paths.get(name));
        if (raw.length % 4 != 0 || raw.length == 0) throw new AssertionError(name);
        float[] values = new float[raw.length / 4];
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(values);
        return values;
    }

    static void check(String name) throws Exception {
        float[] x = read(name + ".in"), ref = read(name + ".ref");
        EValue input = EValue.from(Tensor.fromBlob(x, new long[]{x.length}));
        try (Module model = Module.load(new File(name + ".pte").getAbsolutePath(), Module.LOAD_MODE_MMAP, 1)) {
            double worst = 0;
            for (int trial = 0; trial < 2; trial++) {
                long start = System.nanoTime();
                float[] out = model.forward(input)[0].toTensor().getDataAsFloatArray();
                double ms = (System.nanoTime() - start) / 1e6;
                if (out.length != ref.length) throw new AssertionError(name);
                for (int i = 0; i < out.length; i++) {
                    double error = Math.abs(out[i] - ref[i]);
                    worst = Math.max(worst, error);
                    if (!(error <= 1e-5 + 1e-4 * Math.abs(ref[i])))
                        throw new AssertionError(name + " index=" + i + " actual=" + out[i] + " expected=" + ref[i]);
                }
                System.out.printf(Locale.ROOT, "%s trial=%d ms=%.3f max_abs=%.9g%n", name, trial, ms, worst);
            }
        }
    }

    public static void main(String[] args) {
        try {
            for (String name : args) check(name);
            System.exit(0);
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
    }
}
