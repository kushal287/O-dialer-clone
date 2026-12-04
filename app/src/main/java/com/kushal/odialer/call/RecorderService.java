package com.kushal.odialer.call;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import com.kushal.odialer.R;
import com.kushal.odialer.data.Recordings;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.List;

/** Foreground service (microphone type) that records the current call. */
public class RecorderService extends Service {
    private static final String ACTION_START = "start";
    private static final String ACTION_STOP = "stop";
    private static final String EXTRA_NUMBER = "number";
    private static final String EXTRA_LABEL = "label";

    private static volatile boolean recording;
    private static volatile long startedAt;

    private MediaRecorder recorder;
    private ParcelFileDescriptor pfd;
    private Uri uri;

    public static boolean isRecording() { return recording; }

    /** Elapsed recording time in seconds. */
    public static long elapsed() {
        return recording ? (SystemClock.elapsedRealtime() - startedAt) / 1000 : 0;
    }

    public static void start(Context c, String number, String label) {
        Intent i = new Intent(c, RecorderService.class).setAction(ACTION_START)
                .putExtra(EXTRA_NUMBER, number).putExtra(EXTRA_LABEL, label);
        try {
            c.startForegroundService(i);
        } catch (Exception e) {
            Ui.toast(c, R.string.recording_failed);
        }
    }

    public static void stop(Context c) {
        try {
            c.startService(new Intent(c, RecorderService.class).setAction(ACTION_STOP));
        } catch (Exception e) {
            recording = false;
        }
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            Notification n = new Notification.Builder(this, CallNotifier.CH_RECORDING)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(getString(R.string.recording_notif))
                    .setContentText(intent.getStringExtra(EXTRA_LABEL))
                    .setOngoing(true)
                    .setColor(getColor(R.color.od_red))
                    .setContentIntent(CallNotifier.activity(this, 8, InCallActivity.intent(this, false)))
                    .build();
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(CallNotifier.ID_RECORDING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                else startForeground(CallNotifier.ID_RECORDING, n);
            } catch (Exception e) {
                fail();
                return START_NOT_STICKY;
            }
            if (!recording) begin(intent.getStringExtra(EXTRA_NUMBER), intent.getStringExtra(EXTRA_LABEL));
        } else {
            end();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private List<Integer> sources() {
        List<Integer> s = new ArrayList<>();
        String pref = Prefs.recordSource(this);
        boolean privileged = checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT") == PackageManager.PERMISSION_GRANTED;
        if ("voice_call".equals(pref) || ("auto".equals(pref) && privileged)) s.add(MediaRecorder.AudioSource.VOICE_CALL);
        if ("voice_comm".equals(pref) || "auto".equals(pref)) s.add(MediaRecorder.AudioSource.VOICE_COMMUNICATION);
        if ("auto".equals(pref)) s.add(MediaRecorder.AudioSource.VOICE_RECOGNITION);
        s.add(MediaRecorder.AudioSource.MIC);
        return s;
    }

    private void begin(String number, String label) {
        uri = Recordings.create(this, Recordings.fileName(label, number, System.currentTimeMillis()));
        if (uri == null) { fail(); return; }
        for (int source : sources()) {
            try {
                pfd = getContentResolver().openFileDescriptor(uri, "w");
                if (pfd == null) continue;
                MediaRecorder r = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
                r.setAudioSource(source);
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioChannels(1);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(96000);
                r.setOutputFile(pfd.getFileDescriptor());
                r.prepare();
                r.start();
                recorder = r;
                recording = true;
                startedAt = SystemClock.elapsedRealtime();
                Ui.toast(this, R.string.recording_started);
                CallManager.changed();
                return;
            } catch (Exception e) {
                closePfd();
            }
        }
        fail();
    }

    private void end() {
        if (recorder == null) { recording = false; return; }
        boolean ok = true;
        try {
            recorder.stop();
        } catch (Exception e) {
            ok = false;
        }
        try { recorder.release(); } catch (Exception ignored) { }
        recorder = null;
        closePfd();
        recording = false;
        if (uri != null) {
            if (ok) {
                Recordings.publish(this, uri);
                Ui.toast(this, R.string.recording_saved);
            } else Recordings.delete(this, uri);
        }
        uri = null;
        Bg.main(new Runnable() {
            @Override
            public void run() { CallManager.changed(); }
        });
    }

    private void closePfd() {
        if (pfd != null) try { pfd.close(); } catch (Exception ignored) { }
        pfd = null;
    }

    private void fail() {
        recording = false;
        if (uri != null) Recordings.delete(this, uri);
        uri = null;
        Ui.toast(this, R.string.recording_failed);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        CallManager.changed();
    }

    @Override
    public void onDestroy() {
        if (recorder != null) end();
        super.onDestroy();
    }
}
