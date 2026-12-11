package vn.luyennoi.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/** Fires at each reminder hour, and re-arms the schedule after a reboot, update or clock change. */
public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (Reminders.ACTION_REMIND.equals(action) && Reminders.enabled(context)) {
            Reminders.show(context, Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        }
        Reminders.scheduleNext(context);
    }
}
