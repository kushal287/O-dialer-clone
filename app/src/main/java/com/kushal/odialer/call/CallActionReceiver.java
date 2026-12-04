package com.kushal.odialer.call;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.telecom.Call;

import com.kushal.odialer.R;
import com.kushal.odialer.ui.DetailsActivity;

/** Handles notification buttons and call-back reminders. */
public class CallActionReceiver extends BroadcastReceiver {
    public static final String ACTION_DECLINE = "com.kushal.odialer.DECLINE";
    public static final String ACTION_HANGUP = "com.kushal.odialer.HANGUP";
    public static final String ACTION_SPEAKER = "com.kushal.odialer.SPEAKER";
    public static final String ACTION_MUTE = "com.kushal.odialer.MUTE";
    public static final String ACTION_REMIND = "com.kushal.odialer.REMIND";
    private static final String EXTRA_NUMBER = "number";
    private static final String EXTRA_NAME = "name";

    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        Call p = CallManager.primary();
        switch (a) {
            case ACTION_DECLINE: CallManager.reject(CallManager.ringing(), null); break;
            case ACTION_HANGUP: CallManager.hangup(p); break;
            case ACTION_SPEAKER: CallManager.toggleSpeaker(); break;
            case ACTION_MUTE: CallManager.toggleMute(); break;
            case ACTION_REMIND: showReminder(c, i.getStringExtra(EXTRA_NUMBER), i.getStringExtra(EXTRA_NAME)); break;
        }
    }

    /** Schedules a "call back" notification 10 minutes from now. */
    public static void scheduleReminder(Context c, String number, String name) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || number == null) return;
        Intent i = new Intent(c, CallActionReceiver.class).setAction(ACTION_REMIND)
                .putExtra(EXTRA_NUMBER, number).putExtra(EXTRA_NAME, name);
        PendingIntent pi = PendingIntent.getBroadcast(c, number.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 10 * 60 * 1000L, pi);
    }

    private void showReminder(Context c, String number, String name) {
        if (number == null) return;
        String who = name == null ? number : name;
        PendingIntent call = PendingIntent.getActivity(c, number.hashCode(),
                new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(c, number.hashCode() + 1,
                new Intent(c, DetailsActivity.class).putExtra(DetailsActivity.EXTRA_NUMBER, number).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CallNotifier.CH_REMINDERS)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(c.getString(R.string.call_back, who))
                .setContentText(c.getString(R.string.missed_call_from, who))
                .setColor(c.getColor(R.color.od_accent))
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_call), c.getString(R.string.call), call).build())
                .build();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        try {
            if (nm != null) nm.notify(2000 + (number.hashCode() & 0xFFF), n);
        } catch (Exception ignored) { }
    }
}
