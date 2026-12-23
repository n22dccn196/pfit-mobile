import java.text.Normalizer;
import java.util.Locale;

/** Explicit alarm-list requests only. The caller owns cancellation and UI verification. */
final class IntentBaseline {
    static final String ALARMS = "android.intent.action.SHOW_ALARMS";

    static String resolve(String request, boolean takenOver) {
        if (request == null || takenOver) return null;
        String text = Normalizer.normalize(request.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").trim().replaceAll("\\s+", " ");
        return text.matches("(?:(?:mo|xem) (?:danh sach )?bao thuc|(?:open|show) (?:the )?alarms)")
                ? ALARMS : null;
    }
}
