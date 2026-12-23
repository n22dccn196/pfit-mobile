package vn.e07.voice;

/** A recognition result belongs to one editor, even across service reconnects. */
final class VoiceDraft {
    private static final java.util.concurrent.atomic.AtomicLong ids =
            new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
    private long pending;
    private String text = "";

    String text() { return text; }

    long listen() {
        pending = ids.incrementAndGet();
        return pending;
    }

    void edit(String value) {
        pending = 0;
        text = value;
    }

    boolean finish(long id, String transcript) {
        if (id == 0 || id != pending) return false;
        pending = 0;
        if (transcript != null && !transcript.trim().isEmpty()) text = transcript.trim();
        return true;
    }
}
