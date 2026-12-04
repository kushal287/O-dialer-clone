package com.kushal.odialer.call;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallAudioState;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Perms;

/** Incoming / ongoing call notifications. */
public final class CallNotifier {
    public static final String CH_INCOMING = "incoming_calls";
    public static final String CH_ONGOING = "ongoing_calls";
    public static final String CH_RECORDING = "call_recording";
    public static final String CH_REMINDERS = "call_reminders";
    public static final int ID_CALL = 1001;
    public static final int ID_RECORDING = 1002;

    private CallNotifier() {}

    public static void createChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel in = new NotificationChannel(CH_INCOMING, c.getString(R.string.ch_incoming), NotificationManager.IMPORTANCE_HIGH);
        in.setSound(null, null);
        in.enableVibration(false);
        in.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(in);
        NotificationChannel on = new NotificationChannel(CH_ONGOING, c.getString(R.string.ch_ongoing), NotificationManager.IMPORTANCE_DEFAULT);
        on.setSound(null, null);
        on.enableVibration(false);
        on.setShowBadge(false);
        on.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(on);
        NotificationChannel rec = new NotificationChannel(CH_RECORDING, c.getString(R.string.ch_recording), NotificationManager.IMPORTANCE_LOW);
        rec.setShowBadge(false);
        nm.createNotificationChannel(rec);
        NotificationChannel rem = new NotificationChannel(CH_REMINDERS, c.getString(R.string.ch_reminders), NotificationManager.IMPORTANCE_HIGH);
        nm.createNotificationChannel(rem);
    }

    public static boolean canShowHeadsUp(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !nm.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 33 && !Perms.has(c, Manifest.permission.POST_NOTIFICATIONS)) return false;
        NotificationChannel ch = nm.getNotificationChannel(CH_INCOMING);
        return ch == null || ch.getImportance() >= NotificationManager.IMPORTANCE_HIGH;
    }

    static PendingIntent activity(Context c, int req, Intent i) {
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent broadcast(Context c, String action, int req) {
        Intent i = new Intent(c, CallActionReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void update(Context c) {
        Call call = CallManager.primary();
        if (call == null) { cancel(c); return; }
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        try {
            nm.notify(ID_CALL, CallManager.state(call) == Call.STATE_RINGING ? incoming(c, call) : ongoing(c, call));
        } catch (Exception ignored) { }
    }

    public static void cancel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID_CALL);
    }

    private static Person person(Context c, CallManager.Info info) {
        Person.Builder b = new Person.Builder().setName(info.title(c)).setImportant(true);
        Bitmap bm = info.photo == null ? null : Avatar.load(c, info.photo);
        if (bm != null) b.setIcon(Icon.createWithBitmap(bm));
        return b.build();
    }

    private static Notification incoming(Context c, Call call) {
        CallManager.Info info = CallManager.info(call);
        Intent open = InCallActivity.intent(c, false);
        PendingIntent full = activity(c, 1, open);
        PendingIntent answer = activity(c, 2, InCallActivity.intent(c, false).setAction(InCallActivity.ACTION_ANSWER));
        PendingIntent decline = broadcast(c, CallActionReceiver.ACTION_DECLINE, 3);
        Notification.Builder b = new Notification.Builder(c, CH_INCOMING)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(info.title(c))
                .setContentText(c.getString(R.string.incoming_call))
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(c.getColor(R.color.od_accent))
                .setContentIntent(full)
                .setFullScreenIntent(full, true);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setStyle(Notification.CallStyle.forIncomingCall(person(c, info), decline, answer));
        } else {
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_call_end), c.getString(R.string.decline), decline).build());
            b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_call), c.getString(R.string.answer), answer).build());
        }
        return b.build();
    }

    private static Notification ongoing(Context c, Call call) {
        CallManager.Info info = CallManager.info(call);
        int st = CallManager.state(call);
        String text;
        if (st == Call.STATE_HOLDING) text = c.getString(R.string.on_hold);
        else if (st == Call.STATE_ACTIVE) text = c.getString(CallManager.isRecording() ? R.string.recording : R.string.ongoing_call);
        else text = c.getString(R.string.calling);
        Notification.Builder b = new Notification.Builder(c, CH_ONGOING)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(info.title(c))
                .setContentText(text)
                .setCategory(Notification.CATEGORY_CALL)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(c.getColor(R.color.od_accent))
                .setContentIntent(activity(c, 4, InCallActivity.intent(c, false)));
        long connect = call.getDetails().getConnectTimeMillis();
        if (st == Call.STATE_ACTIVE && connect > 0) {
            b.setWhen(connect).setUsesChronometer(true).setShowWhen(true);
        } else b.setShowWhen(false);
        Bitmap bm = info.photo == null ? null : Avatar.load(c, info.photo);
        if (bm != null) b.setLargeIcon(bm);
        boolean speaker = CallManager.route() == CallAudioState.ROUTE_SPEAKER;
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_speaker),
                c.getString(speaker ? R.string.earpiece : R.string.speaker), broadcast(c, CallActionReceiver.ACTION_SPEAKER, 5)).build());
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_mic_off),
                c.getString(CallManager.isMuted() ? R.string.resume : R.string.mute), broadcast(c, CallActionReceiver.ACTION_MUTE, 6)).build());
        b.addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_call_end),
                c.getString(R.string.hang_up), broadcast(c, CallActionReceiver.ACTION_HANGUP, 7)).build());
        return b.build();
    }
}
