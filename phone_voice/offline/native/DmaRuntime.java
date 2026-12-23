package vn.e07.voice.offline;


import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Offline DMA-2B inference boundary. Never dispatches Android actions. */
public final class DmaRuntime implements AutoCloseable {
  static { System.loadLibrary("dma2b"); }
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final String directory;
  private volatile boolean closed;

  /** Work directory must contain the verified packed weights and model index. */
  public DmaRuntime(Path modelDirectory) {
    if (modelDirectory == null || !Files.isDirectory(modelDirectory)
        || !Files.isReadable(modelDirectory.resolve("weights.bin"))
        || !Files.isReadable(modelDirectory.resolve("index")))
      throw new IllegalArgumentException("DMA model files are unavailable");
    directory = modelDirectory.toAbsolutePath().toString();
  }

  /** Inference accepts the existing fixture tensor stream and writes hidden output. */
  public Future<Path> infer(Path input, Path output, boolean repack) {
    if (closed) throw new IllegalStateException("DMA runtime is closed");
    if (input == null || output == null || !Files.isReadable(input))
      throw new IllegalArgumentException("DMA input is unavailable");
    return worker.submit(() -> {
      if (closed) throw new IllegalStateException("DMA runtime is closed");
      int rc = nativeInfer(directory, input.toAbsolutePath().toString(),
          output.toAbsolutePath().toString(), repack);
      if (rc != 0) throw new IOException("DMA inference failed (code " + rc + ")");
      if (!Files.isRegularFile(output) || Files.size(output) == 0)
        throw new IOException("DMA inference produced no hidden output");
      return output;
    });
  }

  private static native int nativeInfer(String directory, String input, String output, boolean repack);

  @Override public void close() {
    if (closed) return;
    closed = true;
    worker.shutdown();
  }
}
