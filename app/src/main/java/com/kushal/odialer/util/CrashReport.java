package com.kushal.odialer.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Build;
import android.widget.ScrollView;
import android.widget.TextView;

import com.kushal.odialer.R;

import java.io.PrintWriter;
import java.io.StringWriter;

/** Saves the stack trace of a crash and shows it on the next launch so it can be copied and reported. */
public final class CrashReport {
    private static final String PREFS = "crash_report";
    private static final String KEY = "trace";

    private CrashReport() {}

    public static void install(final Context app) {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    PrintWriter pw = new PrintWriter(sw);
                    String version = "?";
                    try {
                        version = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
                    } catch (Exception ignored) { }
                    pw.println("O Dialer " + version);
                    pw.println(Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE
                            + " (API " + Build.VERSION.SDK_INT + ")");
                    pw.println("Thread: " + t.getName());
                    e.printStackTrace(pw);
                    pw.flush();
                    String s = sw.toString();
                    if (s.length() > 12000) s = s.substring(0, 12000);
                    app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, s).commit();
                } catch (Throwable ignored) { }
                if (prev != null) prev.uncaughtException(t, e);
                else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(10);
                }
            }
        });
    }

    /** Shows the last crash report, if any, once. */
    public static void showIfAny(final Activity a) {
        SharedPreferences sp = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final String trace = sp.getString(KEY, null);
        if (trace == null) return;
        sp.edit().remove(KEY).apply();
        TextView tv = new TextView(a);
        tv.setText(trace);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        int p = Ui.dp(a, 20);
        tv.setPadding(p, Ui.dp(a, 8), p, 0);
        ScrollView sv = new ScrollView(a);
        sv.addView(tv);
        try {
            new AlertDialog.Builder(a)
                    .setTitle(R.string.crash_title)
                    .setView(sv)
                    .setPositiveButton(R.string.copy, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) { Ui.copy(a, "O Dialer crash", trace); }
                    })
                    .setNeutralButton(R.string.share, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) { Dial.shareText(a, trace); }
                    })
                    .setNegativeButton(R.string.close, null)
                    .show();
        } catch (RuntimeException ignored) { }
    }
}
