package com.kushal.odialer.call;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;

import com.kushal.odialer.util.Prefs;

/** Telecom binds to this service while there are calls, when O Dialer is the default phone app. */
public class ODInCallService extends InCallService implements SensorEventListener {
    private SensorManager sensors;
    private boolean flipListening;
    private boolean wasFaceUp;

    @Override
    public void onCreate() {
        super.onCreate();
        CallManager.service = this;
    }

    @Override
    public void onDestroy() {
        stopFlip();
        if (CallManager.service == this) CallManager.service = null;
        super.onDestroy();
    }

    @Override
    public void onCallAdded(Call call) {
        super.onCallAdded(call);
        CallManager.onCallAdded(this, call);
        boolean ringing = CallManager.state(call) == Call.STATE_RINGING;
        if (ringing) {
            startFlip();
            if (!CallNotifier.canShowHeadsUp(this) || isLockedOrOff()) InCallActivity.start(this, false);
        } else {
            InCallActivity.start(this, false);
        }
    }

    @Override
    public void onCallRemoved(Call call) {
        super.onCallRemoved(call);
        CallManager.onCallRemoved(call);
        if (CallManager.ringing() == null) stopFlip();
        if (!CallManager.hasCalls()) CallNotifier.cancel(this);
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState audioState) {
        super.onCallAudioStateChanged(audioState);
        CallManager.onAudio(audioState);
    }

    @Override
    public void onBringToForeground(boolean showDialpad) {
        super.onBringToForeground(showDialpad);
        InCallActivity.start(this, showDialpad);
    }

    private boolean isLockedOrOff() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return (pm != null && !pm.isInteractive()) || (km != null && km.isKeyguardLocked());
    }

    // ---------------- Flip to silence ----------------

    void startFlip() {
        if (flipListening || !Prefs.flipSilence(this)) return;
        sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        Sensor acc = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc == null) return;
        wasFaceUp = false;
        flipListening = sensors.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL);
    }

    void stopFlip() {
        if (flipListening && sensors != null) sensors.unregisterListener(this);
        flipListening = false;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        float z = e.values[2];
        if (z > 6f) wasFaceUp = true;
        else if (z < -8.5f && wasFaceUp) {
            CallManager.silenceRinger(this);
            stopFlip();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { }
}
