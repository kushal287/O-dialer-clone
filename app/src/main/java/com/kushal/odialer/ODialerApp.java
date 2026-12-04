package com.kushal.odialer;

import android.app.Application;

import com.kushal.odialer.call.CallNotifier;
import com.kushal.odialer.util.CrashReport;

public class ODialerApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CrashReport.install(this);
        try {
            CallNotifier.createChannels(this);
        } catch (RuntimeException ignored) { }
    }
}
