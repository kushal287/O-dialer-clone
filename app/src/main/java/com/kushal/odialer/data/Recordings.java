package com.kushal.odialer.data;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;

import com.kushal.odialer.util.Fmt;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Call recordings stored in Music/Recordings/Call Recordings via MediaStore. */
public final class Recordings {
    public static final String REL_PATH = Environment.DIRECTORY_MUSIC + "/Recordings/Call Recordings/";
    private static final Pattern NAME = Pattern.compile("^(.*)_([^_]*)_(\\d{8}-\\d{6})\\.\\w+$");
    private static final String STAMP = "yyyyMMdd-HHmmss";

    private Recordings() {}

    public static final class Rec {
        public Uri uri;
        public String fileName;
        public String label;
        public String number;
        public long date;
        public long durationMs;
        public long size;
    }

    public static String fileName(String label, String number, long when) {
        String safeLabel = label == null ? "" : label.replaceAll("[\\\\/:*?\"<>|_\\n]", " ").trim();
        String safeNum = number == null ? "" : number.replaceAll("[^0-9+*#]", "");
        if (safeLabel.length() == 0) safeLabel = safeNum.length() == 0 ? "Unknown" : safeNum;
        return safeLabel + "_" + safeNum + "_" + new SimpleDateFormat(STAMP, Locale.US).format(new Date(when)) + ".m4a";
    }

    private static Uri collection() {
        return MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    }

    public static Uri create(Context c, String fileName) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        v.put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, REL_PATH);
        v.put(MediaStore.MediaColumns.IS_PENDING, 1);
        v.put(MediaStore.Audio.Media.IS_MUSIC, 0);
        try {
            return c.getContentResolver().insert(collection(), v);
        } catch (Exception e) {
            return null;
        }
    }

    public static void publish(Context c, Uri uri) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.IS_PENDING, 0);
        try {
            c.getContentResolver().update(uri, v, null, null);
        } catch (Exception ignored) { }
    }

    public static boolean delete(Context c, Uri uri) {
        try {
            return c.getContentResolver().delete(uri, null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** All recordings, newest first. If {@code number} is set only that number's recordings. */
    public static List<Rec> list(Context c, String number) {
        List<Rec> out = new ArrayList<>();
        Cursor cu = null;
        try {
            cu = c.getContentResolver().query(collection(), new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                            MediaStore.MediaColumns.DURATION, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED},
                    MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?", new String[]{REL_PATH + "%"},
                    MediaStore.MediaColumns.DATE_ADDED + " DESC");
            if (cu != null) while (cu.moveToNext()) {
                Rec r = new Rec();
                r.uri = ContentUris.withAppendedId(collection(), cu.getLong(0));
                r.fileName = cu.getString(1);
                r.durationMs = cu.getLong(2);
                r.size = cu.getLong(3);
                r.date = cu.getLong(4) * 1000L;
                parse(r);
                if (number != null && !Fmt.same(number, r.number)) continue;
                out.add(r);
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return out;
    }

    private static void parse(Rec r) {
        String n = r.fileName == null ? "" : r.fileName;
        Matcher m = NAME.matcher(n);
        if (m.matches()) {
            r.label = m.group(1);
            r.number = m.group(2);
            try {
                Date d = new SimpleDateFormat(STAMP, Locale.US).parse(m.group(3));
                if (d != null) r.date = d.getTime();
            } catch (Exception ignored) { }
        } else {
            int dot = n.lastIndexOf('.');
            r.label = dot > 0 ? n.substring(0, dot) : n;
            r.number = "";
        }
        if (TextUtils.isEmpty(r.label)) r.label = r.number;
    }
}
