package com.kushal.odialer.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.kushal.odialer.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Typed access to all user settings. */
public final class Prefs {
    public static final String THEME = "theme";                 // system | light | dark
    public static final String DIALPAD_TONES = "dialpad_tones";
    public static final String DIALPAD_VIBRATE = "dialpad_vibrate";
    public static final String T9 = "t9";
    public static final String VIBRATE_CONNECT = "vibrate_connect";
    public static final String VIBRATE_END = "vibrate_end";
    public static final String FLIP_SILENCE = "flip_silence";
    public static final String PROXIMITY = "proximity";
    public static final String VOLUME_SILENCE = "volume_silence";
    public static final String AUTO_RECORD = "auto_record";     // off | all | unknown | specified
    public static final String AUTO_RECORD_NUMBERS = "auto_record_numbers";
    public static final String RECORD_SOURCE = "record_source"; // auto | voice_call | voice_comm | mic
    public static final String RECORD_SPEAKER = "record_speaker";
    public static final String DEFAULT_SIM = "default_sim";     // "" = ask, otherwise PhoneAccountHandle id
    public static final String BLOCK_UNKNOWN = "block_unknown";
    public static final String BLOCK_PRIVATE = "block_private";
    public static final String GROUP_RECENTS = "group_recents";
    public static final String SHOW_PHOTOS = "show_photos";
    public static final String SORT_LAST = "sort_last";
    public static final String NAME_LAST_FIRST = "name_last_first";
    public static final String QUICK_RESPONSES = "quick_responses";
    public static final String SPEED_DIAL = "speed_dial_";
    public static final String ONBOARDED = "onboarded";

    private static SharedPreferences sp;

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences("odialer", Context.MODE_PRIVATE);
        return sp;
    }

    public static boolean bool(Context c, String key, boolean def) { return get(c).getBoolean(key, def); }
    public static void put(Context c, String key, boolean v) { get(c).edit().putBoolean(key, v).apply(); }
    public static String str(Context c, String key, String def) { return get(c).getString(key, def); }
    public static void put(Context c, String key, String v) { get(c).edit().putString(key, v).apply(); }

    public static String theme(Context c) { return str(c, THEME, "system"); }
    public static boolean tones(Context c) { return bool(c, DIALPAD_TONES, true); }
    public static boolean keyVibrate(Context c) { return bool(c, DIALPAD_VIBRATE, true); }
    public static boolean t9(Context c) { return bool(c, T9, true); }
    public static boolean vibrateConnect(Context c) { return bool(c, VIBRATE_CONNECT, true); }
    public static boolean vibrateEnd(Context c) { return bool(c, VIBRATE_END, false); }
    public static boolean flipSilence(Context c) { return bool(c, FLIP_SILENCE, true); }
    public static boolean proximity(Context c) { return bool(c, PROXIMITY, true); }
    public static boolean volumeSilence(Context c) { return bool(c, VOLUME_SILENCE, true); }
    public static String autoRecord(Context c) { return str(c, AUTO_RECORD, "off"); }
    public static String recordSource(Context c) { return str(c, RECORD_SOURCE, "auto"); }
    public static boolean recordSpeaker(Context c) { return bool(c, RECORD_SPEAKER, false); }
    public static String defaultSim(Context c) { return str(c, DEFAULT_SIM, ""); }
    public static boolean blockUnknown(Context c) { return bool(c, BLOCK_UNKNOWN, false); }
    public static boolean blockPrivate(Context c) { return bool(c, BLOCK_PRIVATE, false); }
    public static boolean groupRecents(Context c) { return bool(c, GROUP_RECENTS, true); }
    public static boolean showPhotos(Context c) { return bool(c, SHOW_PHOTOS, true); }
    public static boolean sortLast(Context c) { return bool(c, SORT_LAST, false); }
    public static boolean nameLastFirst(Context c) { return bool(c, NAME_LAST_FIRST, false); }

    public static Set<String> autoRecordNumbers(Context c) {
        return new HashSet<>(get(c).getStringSet(AUTO_RECORD_NUMBERS, new HashSet<String>()));
    }

    public static void setAutoRecordNumbers(Context c, Set<String> s) {
        get(c).edit().putStringSet(AUTO_RECORD_NUMBERS, new HashSet<>(s)).apply();
    }

    public static List<String> quickResponses(Context c) {
        String raw = get(c).getString(QUICK_RESPONSES, null);
        if (raw == null) return new ArrayList<>(Arrays.asList(c.getResources().getStringArray(R.array.default_quick_responses)));
        List<String> out = new ArrayList<>();
        for (String s : raw.split("\n")) if (s.trim().length() > 0) out.add(s);
        return out;
    }

    public static void setQuickResponses(Context c, List<String> list) {
        if (list == null) { get(c).edit().remove(QUICK_RESPONSES).apply(); return; }
        StringBuilder sb = new StringBuilder();
        for (String s : list) { if (sb.length() > 0) sb.append('\n'); sb.append(s.replace('\n', ' ')); }
        get(c).edit().putString(QUICK_RESPONSES, sb.toString()).apply();
    }

    public static String speedDial(Context c, int key) { return str(c, SPEED_DIAL + key, null); }

    public static void setSpeedDial(Context c, int key, String number) {
        if (number == null) get(c).edit().remove(SPEED_DIAL + key).apply();
        else put(c, SPEED_DIAL + key, number);
    }
}
