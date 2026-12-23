package vn.e07.voice;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Reads the compact DMA candidate table and scores it against two hidden slots. */
public final class DmaDecoder {
  private static final int WIDTH = 2048;
  private static final int ROW_BYTES = WIDTH * 4;

  private DmaDecoder() {}

  public static final class Result {
    public final String action;
    public final String target;
    public final double actionProbability;
    public final double targetProbability;

    private Result(String action, String target, double actionProbability,
        double targetProbability) {
      this.action = action;
      this.target = target;
      this.actionProbability = actionProbability;
      this.targetProbability = targetProbability;
    }
  }

  /**
   * Decode the action and target candidate groups in a little-endian .head file.
   * The .hidden file stores fixed-width 2048-float vectors, indexed by each
   * group's slot number.
   */
  public static Result decode(File head, File hidden) throws IOException {
    if (head == null || hidden == null || !head.isFile() || !hidden.isFile())
      throw new IOException("DMA head or hidden file is unavailable");
    try (RandomAccessFile h = new RandomAccessFile(head, "r");
         RandomAccessFile x = new RandomAccessFile(hidden, "r")) {
      Group action = readGroup(h, x);
      Group target = readGroup(h, x);
      return new Result(action.label, target.label, action.probability, target.probability);
    }
  }

  private static final class Group {
    final String label;
    final double probability;
    Group(String label, double probability) { this.label = label; this.probability = probability; }
  }

  private static Group readGroup(RandomAccessFile head, RandomAccessFile hidden) throws IOException {
    int slot = readInt(head, 5500);
    int count = readInt(head, 64);
    if (count == 0) throw new IOException("empty DMA candidate table");
    long offset = (long) slot * ROW_BYTES;
    if (offset < 0 || offset > hidden.length() - ROW_BYTES)
      throw new IOException("DMA hidden slot is outside the file");
    hidden.seek(offset);
    float[] vector = new float[WIDTH];
    for (int i = 0; i < WIDTH; i++) vector[i] = Float.intBitsToFloat(readRawInt(hidden));

    String[] labels = new String[count];
    double[] scores = new double[count];
    int best = -1;
    for (int i = 0; i < count; i++) {
      byte[] raw = new byte[32];
      head.readFully(raw);
      int length = 0;
      while (length < raw.length && raw[length] != 0) length++;
      labels[i] = new String(raw, 0, length, "UTF-8");
      int variants = readInt(head, 16);
      if (variants == 0) throw new IOException("empty DMA variant table");
      double peak = Double.NEGATIVE_INFINITY;
      for (int v = 0; v < variants; v++) {
        double score = 0;
        for (int j = 0; j < WIDTH; j++) {
          float row = Float.intBitsToFloat(readRawInt(head));
          score += (double) vector[j] * row;
        }
        if (Double.isNaN(score) || Double.isInfinite(score))
          throw new IOException("non-finite DMA candidate score");
        peak = Math.max(peak, score);
      }
      scores[i] = peak;
      if (!"status".equals(labels[i]) && (best < 0 || peak > scores[best])) best = i;
    }
    if (best < 0) throw new IOException("DMA candidate table has no selectable label");
    double sum = 0;
    for (double score : scores) sum += Math.exp(score - scores[best]);
    return new Group(labels[best], 1.0 / sum);
  }

  /** Read the native format's signed 32-bit little-endian integer with bounds. */
  private static int readInt(RandomAccessFile file, int max) throws IOException {
    int value = readRawInt(file);
    if (value < 0 || value > max) throw new IOException("invalid DMA header value");
    return value;
  }

  private static int readRawInt(RandomAccessFile file) throws IOException {
    int a = file.read();
    int b = file.read();
    int c = file.read();
    int d = file.read();
    if ((a | b | c | d) < 0) throw new IOException("truncated DMA file");
    return a | (b << 8) | (c << 16) | (d << 24);
  }
}
