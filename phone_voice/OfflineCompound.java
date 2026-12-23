package vn.e07.voice;

import android.content.Intent;
import android.provider.AlarmClock;

/** Android intents for the two side effects in a compound offline plan. */
final class OfflineCompound {
    static Intent alarm(CompoundPlan plan) {
        return new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, plan.alarm.getHour())
                .putExtra(AlarmClock.EXTRA_MINUTES, plan.alarm.getMinute())
                .putExtra(AlarmClock.EXTRA_MESSAGE, "PFIT")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static Intent note(String content) {
        return new Intent(Intent.ACTION_CREATE_NOTE)
                .putExtra(Intent.EXTRA_TEXT, content)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    private OfflineCompound() {}
}
