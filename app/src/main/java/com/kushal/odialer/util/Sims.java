package com.kushal.odialer.util;

import android.Manifest;
import android.content.Context;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** SIM / phone account helpers for dual-SIM phones. */
public final class Sims {
    private Sims() {}

    public static List<PhoneAccountHandle> accounts(Context c) {
        List<PhoneAccountHandle> out = new ArrayList<>();
        if (!Perms.has(c, Manifest.permission.READ_PHONE_STATE)) return out;
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            List<PhoneAccountHandle> l = tm == null ? null : tm.getCallCapablePhoneAccounts();
            if (l != null) out.addAll(l);
        } catch (SecurityException ignored) { }
        return out;
    }

    public static boolean isMultiSim(Context c) { return accounts(c).size() > 1; }

    public static PhoneAccount account(Context c, PhoneAccountHandle h) {
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            return tm == null ? null : tm.getPhoneAccount(h);
        } catch (Exception e) {
            return null;
        }
    }

    public static String label(Context c, PhoneAccountHandle h) {
        PhoneAccount a = account(c, h);
        if (a != null && !TextUtils.isEmpty(a.getLabel())) return a.getLabel().toString();
        int i = index(c, h == null ? null : h.getId());
        return i > 0 ? "SIM " + i : "SIM";
    }

    /** 1-based slot index for an account id, or 0 if unknown. */
    public static int index(Context c, String accountId) {
        if (accountId == null) return 0;
        List<PhoneAccountHandle> l = accounts(c);
        for (int i = 0; i < l.size(); i++) if (accountId.equals(l.get(i).getId())) return i + 1;
        return 0;
    }

    public static PhoneAccountHandle byId(Context c, String id) {
        if (TextUtils.isEmpty(id)) return null;
        for (PhoneAccountHandle h : accounts(c)) if (id.equals(h.getId())) return h;
        return null;
    }

    /** User's preferred SIM, or null for "ask every time". */
    public static PhoneAccountHandle preferred(Context c) {
        return byId(c, Prefs.defaultSim(c));
    }
}
