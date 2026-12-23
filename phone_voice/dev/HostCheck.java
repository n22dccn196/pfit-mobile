package vn.e07.voice;
import java.io.File;

/** Run after the CPU probe. This uses the same Java decoder as the Android app. */
public class HostCheck {
    public static void main(String[] args) throws Exception {
        DmaDecoder.Result r = DmaDecoder.decode(new File("compact-guided.head"), new File("last.hidden"));
        System.out.println("action=" + r.action + " target=" + r.target);
        if (!"click".equals(r.action) || !"2".equals(r.target)) throw new AssertionError("Expected Chrome at 2");
    }
}
