package local.pfit.inbox;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public final class Inbox extends Activity {
    public void onCreate(Bundle state) {
        super.onCreate(state);
        String time = getIntent().getBooleanExtra("alternate", false) ? "15:30" : "10:30";
        TextView mail = new TextView(this);
        mail.setPadding(50, 70, 50, 50);
        mail.setTextSize(24);
        mail.setText("Test Inbox · Invitations for 2027-01-19\n\n" +
                "From Alex: Design Review at 09:00 for 30 minutes.\n\n" +
                "From Linh: Board Meeting at " + time + " for one hour.\n\n" +
                "From Jo: Team lunch at 12:15 for 45 minutes.");
        setContentView(mail);
    }
}
