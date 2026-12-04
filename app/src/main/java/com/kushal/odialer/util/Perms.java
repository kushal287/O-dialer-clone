package com.kushal.odialer.util;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telecom.TelecomManager;

import java.util.ArrayList;
import java.util.List;

/** Runtime permission and default-dialer role helpers. */
public final class Perms {
    public static final int REQ_CORE = 101;
    public static final int REQ_ROLE_DIALER = 102;
    public static final int REQ_ROLE_SCREENING = 103;
    public static final int REQ_MIC = 104;
    public static final int REQ_MEDIA = 105;

    private Perms() {}

    public static String[] core() {
        List<String> p = new ArrayList<>();
        p.add(Manifest.permission.READ_CALL_LOG);
        p.add(Manifest.permission.WRITE_CALL_LOG);
        p.add(Manifest.permission.READ_CONTACTS);
        p.add(Manifest.permission.WRITE_CONTACTS);
        p.add(Manifest.permission.CALL_PHONE);
        p.add(Manifest.permission.READ_PHONE_STATE);
        p.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 31) p.add(Manifest.permission.BLUETOOTH_CONNECT);
        return p.toArray(new String[0]);
    }

    public static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasAll(Context c, String... perms) {
        for (String p : perms) if (!has(c, p)) return false;
        return true;
    }

    public static String[] missing(Context c, String... perms) {
        List<String> m = new ArrayList<>();
        for (String p : perms) if (!has(c, p)) m.add(p);
        return m.toArray(new String[0]);
    }

    public static boolean canReadLog(Context c) { return has(c, Manifest.permission.READ_CALL_LOG); }
    public static boolean canReadContacts(Context c) { return has(c, Manifest.permission.READ_CONTACTS); }

    /** Requests the given permissions if any is missing. Returns true when all are already granted. */
    public static boolean ensure(Activity a, int req, String... perms) {
        String[] m = missing(a, perms);
        if (m.length == 0) return true;
        a.requestPermissions(m, req);
        return false;
    }

    public static boolean isDefaultDialer(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = c.getSystemService(RoleManager.class);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) return rm.isRoleHeld(RoleManager.ROLE_DIALER);
            }
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            return tm != null && c.getPackageName().equals(tm.getDefaultDialerPackage());
        } catch (Exception e) {
            return false;
        }
    }

    public static void requestDefaultDialer(Activity a) {
        try {
            RoleManager rm = a.getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
                a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQ_ROLE_DIALER);
                return;
            }
        } catch (Exception ignored) { }
        try {
            Intent i = new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER);
            i.putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, a.getPackageName());
            a.startActivityForResult(i, REQ_ROLE_DIALER);
        } catch (Exception e) {
            try {
                a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            } catch (Exception ignored) { }
        }
    }

    public static boolean isScreeningHeld(Context c) {
        try {
            RoleManager rm = c.getSystemService(RoleManager.class);
            return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        } catch (Exception e) {
            return false;
        }
    }

    public static void requestScreening(Activity a) {
        try {
            RoleManager rm = a.getSystemService(RoleManager.class);
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                a.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), REQ_ROLE_SCREENING);
            }
        } catch (Exception ignored) { }
    }
}
