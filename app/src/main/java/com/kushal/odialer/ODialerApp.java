package com.kushal.odialer;

import android.app.Application;

import com.kushal.odialer.call.CallNotifier;

public class ODialerApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CallNotifier.createChannels(this);
    }
}
