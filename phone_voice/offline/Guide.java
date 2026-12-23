import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Experimental, local-only guide selector. Screen predicates come from the caller. */
final class Guide {
    private static final Pattern TIMES = Pattern.compile("tinh ([0-9]{1,6}) (?:nhan|x|\\*) ([0-9]{1,6})");
    private final String open, step, expected;
    private boolean detached;

    private Guide(String open, String step, String expected) {
        this.open=open;
        this.step=step;
        this.expected=expected;
    }

    static Guide select(String phrase) {
        String key = Normalizer.normalize(phrase.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ','d').trim()
                .replaceAll("\\s+", " ").replaceFirst("[.?!]$", "")
                .replaceFirst("^(cho toi|giup toi) ", "").replaceFirst(" giup toi$", "");
        if (key.matches("(mo|bat) (ung dung )?dong ho"))
            return new Guide("Open Clock", null, null);
        if (key.matches("(mo|xem) (danh sach )?bao thuc"))
            return new Guide("Open Clock", "Tap the Alarms tab", null);
        Matcher m = TIMES.matcher(key);
        if (m.matches()) {
            long a=Long.parseLong(m.group(1)), b=Long.parseLong(m.group(2));
            return new Guide("Open Calculator","Calculate "+a+" * "+b, Long.toString(a*b));
        }
        return null;
    }

    String next(boolean inTargetApp, boolean verifiedDestination) {
        if (detached) return "STOP";
        if (!inTargetApp) return open;
        return step==null || verifiedDestination ? "DONE" : step;
    }

    boolean resultMatches(String value) {
        return expected!=null && expected.equals(value);
    }

    void takeOver() { detached=true; }

    boolean canLearn(boolean inTargetApp, boolean verifiedDestination) {
        return !detached && inTargetApp && verifiedDestination;
    }
}
