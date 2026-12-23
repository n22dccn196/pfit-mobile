package vn.e07.voice;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Builds the compact DMA-2B input and candidate table for one current screen. */
public final class DmaInput {
  private static final int IMAGE_TOKEN = 125030;
  private static final int[] ACTION_TOKENS;
  static {
    try {
      byte[] raw = Files.readAllBytes(new File("out/live/compact-guided.input").toPath());
      ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
      int n = b.getInt();
      b.position(16 + 720 * 4);
      ACTION_TOKENS = new int[142];
      for (int i = 0; i < ACTION_TOKENS.length; i++) ACTION_TOKENS[i] = b.getInt();
      if (n < 862) throw new IllegalStateException("bad question fixture");
    } catch (Exception e) { throw new ExceptionInInitializerError(e); }
  }

  private DmaInput() {}

  public static void write(File dir, String goal, String instruction, String[] labels,
      int[][] boxes, int width, int height, float[] patches) throws Exception {
    if (dir == null || labels == null || boxes == null || patches == null || width <= 0 || height <= 0)
      throw new IllegalArgumentException("invalid DMA input arguments");
    if (labels.length != boxes.length) throw new IllegalArgumentException("labels/boxes length mismatch");
    if (labels.length == 0 || labels.length > 48) throw new IllegalArgumentException("need 1..48 candidates");
    if (patches.length % 1536 != 0) throw new IllegalArgumentException("patch rows must contain 1536 floats");
    int grid = patches.length / 1536;
    if (grid == 0) throw new IllegalArgumentException("patch rows are empty");
    // The phone camera preprocessor emits a fixed 46x20 image grid (230 patch rows).
    // Patch count alone cannot recover orientation or aspect ratio.
    int h = 46, w = 20;
    if (grid != h * w / 4) throw new IllegalArgumentException("camera patch rows must match the 46x20 grid");
    DmaBpe bpe = new DmaBpe(new File(dir, "tokenizer.json"));
    List<Integer> ids = new ArrayList<>();
    ids.add(124894); ids.add(124899); ids.add(5922); ids.add(207); ids.add(125009);
    for (int i = 0; i < grid; i++) ids.add(IMAGE_TOKEN);
    ids.add(125010);
    StringBuilder prompt = new StringBuilder();
    prompt.append("Goal: ").append(goal == null ? "" : goal).append('\n');
    if (instruction != null && !instruction.isEmpty()) prompt.append("Step instruction: ").append(instruction).append('\n');
    prompt.append("Progress: step 1, 0 actions done\nCurrent app: unknown\nPrevious actions: none\nElements on screen (id: label | type | state | position):\n");
    for (int i = 0; i < labels.length; i++) {
      int[] box = boxes[i]; if (box == null || box.length != 4) throw new IllegalArgumentException("box must be xyxy");
      prompt.append('[').append(i + 1).append("] ").append(labels[i]).append(" | unknown | click | x:")
          .append(percent(box[0], width)).append("-").append(percent(box[2], width)).append("% y:")
          .append(percent(box[1], height)).append("-").append(percent(box[3], height)).append("%\n");
    }
    prompt.append('\n');
    for (int id : bpe.encode(prompt.toString())) ids.add(id);
    int state = ids.size();
    int q1 = ids.size(); for (int id : ACTION_TOKENS) ids.add(id);
    StringBuilder q = new StringBuilder("QUESTION:\nThe element the next action acts on: its [id] in the element list.\n\nOptions:\n");
    for (int i = 0; i < labels.length; i++) q.append((char)('A' + i)).append(" [").append(i + 1).append("] ").append(labels[i]).append('\n');
    q.append("\nReply with the option code only.");
    int q2 = ids.size(); for (int id : bpe.encode(q.toString())) ids.add(id);
    for (int id : new int[]{124900,207,124899,63514,207,124901,124902}) ids.add(id);
    int n = ids.size(); if (n > 5500) throw new IllegalArgumentException("prompt exceeds model limit");
    int[] group = new int[n]; Arrays.fill(group, -1);
    for (int i = q1; i < q1 + ACTION_TOKENS.length; i++) group[i] = 1;
    for (int i = q2; i < n - 7; i++) group[i] = 2;
    dir.mkdirs();
    try (DataOutputStream out = new DataOutputStream(new FileOutputStream(new File(dir, "input.bin")))) {
      leInt(out, n); leInt(out, state); leInt(out, h); leInt(out, w);
      for (int x : ids) leInt(out, x); for (int x : group) leInt(out, x);
      for (float x : patches) leFloat(out, x);
      writeRotary(out, new File(dir, "vision_rotary.bin"), 2 * 64 * h * w);
      writeRotary(out, new File(dir, "text_full_rotary.bin"), 2 * 128 * n);
      writeRotary(out, new File(dir, "text_sliding_rotary.bin"), 2 * 128 * n);
    }
    buildHead(dir, q1 + ACTION_TOKENS.length - 1, q2 + (n - 7 - q2) - 1, labels);
  }

  private static String percent(int x, int size) { return Integer.toString(Math.max(0, Math.min(100, (int)Math.round(100.0 * x / size)))); }
  private static void writeRotary(DataOutputStream out, File f, int floats) throws Exception {
    byte[] b = Files.readAllBytes(f.toPath()); int need = floats * 4;
    if (b.length < need) throw new IllegalArgumentException("rotary asset too short: " + f.getName());
    out.write(b, 0, need);
  }
  private static void leInt(DataOutputStream o, int v) throws Exception { o.write(v); o.write(v >>> 8); o.write(v >>> 16); o.write(v >>> 24); }
  private static void leFloat(DataOutputStream o, float v) throws Exception { leInt(o, Float.floatToIntBits(v)); }

  private static void buildHead(File dir, int actionSlot, int targetSlot, String[] labels) throws Exception {
    byte[] src = Files.readAllBytes(new File("candidate-head.bin").toPath());
    ByteBuffer b = ByteBuffer.wrap(src).order(ByteOrder.LITTLE_ENDIAN);
    File outFile = new File(dir, "head.bin");
    try (DataOutputStream out = new DataOutputStream(new FileOutputStream(outFile))) {
      copyGroup(b, out, actionSlot, 48, labels, false);
      copyGroup(b, out, targetSlot, labels.length, labels, true);
    }
  }
  private static void copyGroup(ByteBuffer b, DataOutputStream out, int slot, int max, String[] labels, boolean targets) throws Exception {
    int oldSlot=b.getInt(), oldCount=b.getInt(); leInt(out, slot); leInt(out, Math.min(oldCount, max));
    for(int i=0;i<Math.min(oldCount,max);i++) {
      byte[] name=new byte[32]; b.get(name); int variants=b.getInt();
      if(targets) { Arrays.fill(name,(byte)0); byte[] s=Integer.toString(i+1).getBytes("UTF-8"); System.arraycopy(s,0,name,0,s.length); }
      out.write(name); leInt(out,variants);
      byte[] rows=new byte[variants*2048*4]; b.get(rows); out.write(rows);
    }
  }
}
