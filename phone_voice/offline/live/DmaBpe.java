package vn.e07.voice;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Exact byte-level BPE encoder for the exported DMA-2B tokenizer.json. */
public final class DmaBpe {
  private static final Pattern VOCAB_ENTRY = Pattern.compile("\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"\\s*:\\s*(\\d+)");
  private static final Pattern MERGE_ENTRY = Pattern.compile("\\[\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"\\s*,\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"\\s*\\]");
  private static final Pattern SPLIT = Pattern.compile("(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\\r\\n\\p{L}\\p{N}]?\\p{L}+|\\p{N}{1,3}| ?[^\\s\\p{L}\\p{N}]+[\\r\\n]*|\\s*[\\r\\n]+|\\s+(?!\\S)|\\s+");
  private static final char[] BYTE_ENCODER = makeByteEncoder();
  private final Map<String, Integer> vocab = new HashMap<>();
  private final Map<String, Integer> ranks = new HashMap<>();

  public DmaBpe(File tokenizer) throws Exception {
    String json = new String(Files.readAllBytes(tokenizer.toPath()), StandardCharsets.UTF_8);
    int model = json.indexOf("\"model\"");
    int vocabStart = json.indexOf("\"vocab\"", model);
    int mergesStart = json.indexOf("\"merges\"", vocabStart);
    if (model < 0 || vocabStart < 0 || mergesStart < 0) throw new IllegalArgumentException("tokenizer has no BPE model");
    int vocabOpen = json.indexOf('{', vocabStart), vocabClose = matching(json, vocabOpen, '{', '}');
    Matcher vm = VOCAB_ENTRY.matcher(json.substring(vocabOpen + 1, vocabClose));
    while (vm.find()) vocab.put(unescape(vm.group(1)), Integer.parseInt(vm.group(2)));
    int mergeOpen = json.indexOf('[', mergesStart), mergeClose = matchingClose(json, mergeOpen);
    Matcher mm = MERGE_ENTRY.matcher(json.substring(mergeOpen, mergeClose + 1));
    int rank = 0;
    while (mm.find()) ranks.put(mm.group(1) + "\u0000" + mm.group(2), rank++);
    if (vocab.isEmpty() || ranks.isEmpty()) throw new IllegalArgumentException("empty tokenizer BPE tables");
  }

  public int[] encode(String text) {
    List<Integer> out = new ArrayList<>();
    Matcher m = SPLIT.matcher(text);
    while (m.find()) {
      String piece = m.group();
      byte[] bytes = piece.getBytes(StandardCharsets.UTF_8);
      List<String> symbols = new ArrayList<>(bytes.length);
      for (byte value : bytes) symbols.add(String.valueOf(BYTE_ENCODER[value & 255]));
      while (symbols.size() > 1) {
        int best = Integer.MAX_VALUE, at = -1;
        for (int i = 0; i + 1 < symbols.size(); i++) {
          Integer r = ranks.get(symbols.get(i) + "\u0000" + symbols.get(i + 1));
          if (r != null && r < best) { best = r; at = i; }
        }
        if (at < 0) break;
        symbols.set(at, symbols.get(at) + symbols.get(at + 1)); symbols.remove(at + 1);
      }
      for (String symbol : symbols) {
        Integer id = vocab.get(symbol);
        if (id == null) throw new IllegalArgumentException("token missing from DMA vocab: " + symbol);
        out.add(id);
      }
    }
    int[] ids = new int[out.size()];
    for (int i = 0; i < ids.length; i++) ids[i] = out.get(i);
    return ids;
  }

  private static char[] makeByteEncoder() {
    List<Integer> bytes = new ArrayList<>();
    for (int i = 33; i <= 126; i++) bytes.add(i);
    for (int i = 161; i <= 172; i++) bytes.add(i);
    for (int i = 174; i <= 255; i++) bytes.add(i);
    char[] map = new char[256]; boolean[] present = new boolean[256];
    for (int i = 0; i < bytes.size(); i++) { int b = bytes.get(i); map[b] = (char)b; present[b] = true; }
    int extra = 0;
    for (int b = 0; b < 256; b++) if (!present[b]) map[b] = (char)(256 + extra++);
    return map;
  }

  private static String unescape(String s) {
    StringBuilder out = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '\\' && i + 1 < s.length()) { char n = s.charAt(++i); out.append(n == 'u' && i + 4 < s.length() ? unicode(s, i) : escaped(n)); if (n == 'u') i += 4; }
      else out.append(c);
    }
    return out.toString();
  }
  private static int matchingClose(String s, int open) {
    return matching(s, open, '[', ']');
  }
  private static int matching(String s, int open, char left, char right) {
    int depth = 0; boolean quoted = false, escape = false;
    for (int i = open; i < s.length(); i++) {
      char c = s.charAt(i);
      if (quoted) { if (escape) escape = false; else if (c == '\\') escape = true; else if (c == '\"') quoted = false; }
      else if (c == '\"') quoted = true;
      else if (c == left) depth++;
      else if (c == right && --depth == 0) return i;
    }
    throw new IllegalArgumentException("unterminated BPE merge table");
  }
  private static char unicode(String s, int i) { return (char)Integer.parseInt(s.substring(i + 1, i + 5), 16); }
  private static char escaped(char c) { return c == 'n' ? '\n' : c == 'r' ? '\r' : c == 't' ? '\t' : c; }
}
