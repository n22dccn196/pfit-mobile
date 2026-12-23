package vn.e07.voice;

public class VoiceDraftTest {
    public static void main(String[] args) {
        VoiceDraft draft = new VoiceDraft();
        long old = draft.listen();
        long current = draft.listen();
        assert !draft.finish(old, "mở lịch");
        assert draft.finish(current, "  mở đồng hồ ");
        assert draft.text().equals("mở đồng hồ");
        assert !draft.finish(current, "lặp");
        long cancelled = draft.listen();
        assert draft.finish(cancelled, null);
        assert draft.text().equals("mở đồng hồ");
        assert draft.finish(draft.listen(), "  ");
        assert draft.text().equals("mở đồng hồ");
        long pending = draft.listen();
        draft.edit("mở máy tính");
        assert !draft.finish(pending, "mở lịch");
        assert draft.text().equals("mở máy tính");
    }
}
