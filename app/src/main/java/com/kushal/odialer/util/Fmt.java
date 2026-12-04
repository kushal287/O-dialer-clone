package com.kushal.odialer.util;

import android.content.Context;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;

import com.kushal.odialer.R;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Formatting helpers for numbers, times and durations. */
public final class Fmt {
    private static String countryIso;

    private Fmt() {}

    public static String country(Context c) {
        if (countryIso == null) {
            String iso = null;
            try {
                TelephonyManager tm = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    iso = tm.getNetworkCountryIso();
                    if (TextUtils.isEmpty(iso)) iso = tm.getSimCountryIso();
                }
            } catch (Exception ignored) { }
            if (TextUtils.isEmpty(iso)) iso = Locale.getDefault().getCountry();
            countryIso = iso == null ? "US" : iso.toUpperCase(Locale.ROOT);
        }
        return countryIso;
    }

    /** Pretty prints a phone number for display. */
    public static String number(Context c, String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        if (raw.indexOf('*') >= 0 || raw.indexOf('#') >= 0 || raw.indexOf(',') >= 0 || raw.indexOf(';') >= 0) return raw;
        try {
            String f = PhoneNumberUtils.formatNumber(raw, country(c));
            return f == null ? raw : f;
        } catch (Exception e) {
            return raw;
        }
    }

    /** Only dial-able characters. */
    public static String dialable(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '+' || ch == '*' || ch == '#' || ch == ',' || ch == ';') sb.append(ch);
        }
        return sb.toString();
    }

    /** Key used to compare numbers: last 10 digits. */
    public static String key(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
        }
        String d = sb.toString();
        if (d.length() > 10) d = d.substring(d.length() - 10);
        return d.length() == 0 ? raw : d;
    }

    public static boolean same(String a, String b) {
        if (a == null || b == null) return false;
        String ka = key(a), kb = key(b);
        return ka.length() > 0 && ka.equals(kb);
    }

    public static String time(Context c, long ms) {
        return DateFormat.getTimeFormat(c).format(new Date(ms));
    }

    /** Short relative timestamp used in lists. */
    public static String when(Context c, long ms) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        if (sameDay(now, t)) return time(c, ms);
        Calendar y = Calendar.getInstance();
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(y, t)) return c.getString(R.string.yesterday);
        long diff = now.getTimeInMillis() - ms;
        if (diff < 6L * DateUtils.DAY_IN_MILLIS && diff > 0) {
            return DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_WEEKDAY);
        }
        if (now.get(Calendar.YEAR) == t.get(Calendar.YEAR)) {
            return DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_NO_YEAR | DateUtils.FORMAT_NUMERIC_DATE);
        }
        return DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR | DateUtils.FORMAT_NUMERIC_DATE);
    }

    /** Full date + time used in history lists. */
    public static String dateTime(Context c, long ms) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        String day;
        if (sameDay(now, t)) day = c.getString(R.string.today);
        else {
            Calendar y = Calendar.getInstance();
            y.add(Calendar.DAY_OF_YEAR, -1);
            if (sameDay(y, t)) day = c.getString(R.string.yesterday);
            else day = DateUtils.formatDateTime(c, ms, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH
                    | (now.get(Calendar.YEAR) == t.get(Calendar.YEAR) ? DateUtils.FORMAT_NO_YEAR : DateUtils.FORMAT_SHOW_YEAR));
        }
        return day + " " + time(c, ms);
    }

    public static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    public static boolean sameDay(long a, long b) {
        Calendar ca = Calendar.getInstance();
        ca.setTimeInMillis(a);
        Calendar cb = Calendar.getInstance();
        cb.setTimeInMillis(b);
        return sameDay(ca, cb);
    }

    /** 0:05, 12:34, 1:02:03 */
    public static String clock(long seconds) {
        if (seconds < 0) seconds = 0;
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        if (h > 0) return String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s);
        return String.format(Locale.getDefault(), "%02d:%02d", m, s);
    }

    /** 1 min 5 sec */
    public static String duration(long seconds) {
        long h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append(" h ");
        if (m > 0) sb.append(m).append(" min ");
        if (s > 0 || sb.length() == 0) sb.append(s).append(" sec");
        return sb.toString().trim();
    }

    public static String initial(String name) {
        if (TextUtils.isEmpty(name)) return "";
        for (int i = 0; i < name.length(); i++) {
            int cp = name.codePointAt(i);
            if (Character.isLetter(cp)) return new String(Character.toChars(Character.toUpperCase(cp)));
            if (Character.isDigit(cp) || cp == '+') return "";
        }
        return "";
    }

    /** Section letter for A-Z index. */
    public static String section(String name) {
        if (TextUtils.isEmpty(name)) return "#";
        char ch = Character.toUpperCase(name.charAt(0));
        if (ch >= 'A' && ch <= 'Z') return String.valueOf(ch);
        // Latin letters with accents map to their base letter
        String n = java.text.Normalizer.normalize(String.valueOf(ch), java.text.Normalizer.Form.NFD);
        if (n.length() > 0) {
            char b = Character.toUpperCase(n.charAt(0));
            if (b >= 'A' && b <= 'Z') return String.valueOf(b);
        }
        return "#";
    }
}
