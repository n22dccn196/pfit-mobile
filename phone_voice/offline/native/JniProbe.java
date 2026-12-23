package vn.e07.voice.offline;
import java.nio.file.*;
public final class JniProbe {
    public static void main(String[] args) throws Exception {
        Path dir = Paths.get(args[0]);
        try (DmaRuntime dma = new DmaRuntime(dir)) {
            Path result = dma.infer(dir.resolve(args.length > 1 ? args[1] : "compact-guided.input"),
                    dir.resolve("last.hidden"), true).get();
            System.out.println("JNI output bytes=" + Files.size(result));
        }
    }
}
