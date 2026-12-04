package com.kushal.odialer.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog.Calls;
import android.text.TextUtils;

import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Reads, groups and deletes call log entries. */
public final class CallLogRepo {
    private CallLogRepo() {}

    public static final class Entry {
        public long id;
        public String number;
        public String cachedName;
        public String cachedPhoto;
        public int cachedType;
        public String cachedLabel;
        public int type;
        public long date;
        public long duration;
        public String accountId;
        public String location;
        public int presentation;
        public int features;
        public boolean isNew;
    }

    public static final class Group {
        public final List<Entry> entries = new ArrayList<>();
        public ContactsRepo.Contact contact;
        public Entry first() { return entries.get(0); }
        public int count() { return entries.size(); }
        public long[] ids() {
            long[] a = new long[entries.size()];
            for (int i = 0; i < a.length; i++) a[i] = entries.get(i).id;
            return a;
        }
        public String name() {
            if (contact != null) return contact.name;
            return first().cachedName;
        }
        public String photo() {
            if (contact != null) return contact.photoUri;
            return first().cachedPhoto;
        }
    }

    public static boolean isMissed(int type) {
        return type == Calls.MISSED_TYPE;
    }

    public static List<Entry> load(Context c, int limit) {
        List<Entry> out = new ArrayList<>();
        if (!Perms.canReadLog(c)) return out;
        Uri uri = Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, String.valueOf(limit)).build();
        Cursor cu = null;
        try {
            cu = c.getContentResolver().query(uri, new String[]{Calls._ID, Calls.NUMBER, Calls.CACHED_NAME, Calls.CACHED_PHOTO_URI,
                    Calls.CACHED_NUMBER_TYPE, Calls.CACHED_NUMBER_LABEL, Calls.TYPE, Calls.DATE, Calls.DURATION,
                    Calls.PHONE_ACCOUNT_ID, Calls.GEOCODED_LOCATION, Calls.NUMBER_PRESENTATION, Calls.FEATURES, Calls.NEW},
                    null, null, Calls.DATE + " DESC");
            if (cu != null) while (cu.moveToNext()) {
                Entry e = new Entry();
                e.id = cu.getLong(0);
                e.number = cu.getString(1);
                e.cachedName = cu.getString(2);
                e.cachedPhoto = cu.getString(3);
                e.cachedType = cu.getInt(4);
                e.cachedLabel = cu.getString(5);
                e.type = cu.getInt(6);
                e.date = cu.getLong(7);
                e.duration = cu.getLong(8);
                e.accountId = cu.getString(9);
                e.location = cu.getString(10);
                e.presentation = cu.getInt(11);
                e.features = cu.getInt(12);
                e.isNew = cu.getInt(13) != 0;
                out.add(e);
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return out;
    }

    public static List<Entry> forNumber(Context c, String number) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : load(c, 3000)) if (Fmt.same(e.number, number)) out.add(e);
        return out;
    }

    public static List<Group> group(List<Entry> entries, Map<String, ContactsRepo.Contact> idx, boolean similar, boolean missedOnly) {
        List<Group> out = new ArrayList<>();
        Group cur = null;
        for (Entry e : entries) {
            if (missedOnly && !isMissed(e.type)) continue;
            boolean join = cur != null && similar
                    && TextUtils.equals(Fmt.key(cur.first().number), Fmt.key(e.number))
                    && Fmt.sameDay(cur.first().date, e.date)
                    && isMissed(cur.first().type) == isMissed(e.type);
            if (!join) {
                cur = new Group();
                if (idx != null && !TextUtils.isEmpty(e.number)) cur.contact = idx.get(Fmt.key(e.number));
                out.add(cur);
            }
            cur.entries.add(e);
        }
        return out;
    }

    public static int delete(Context c, long[] ids) {
        if (ids.length == 0) return 0;
        int n = 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.length; i++) {
            if (sb.length() > 0) sb.append(',');
            sb.append(ids[i]);
            if (i % 400 == 399 || i == ids.length - 1) {
                try {
                    n += c.getContentResolver().delete(Calls.CONTENT_URI, Calls._ID + " IN (" + sb + ")", null);
                } catch (Exception ignored) { }
                sb.setLength(0);
            }
        }
        return n;
    }

    public static void deleteAll(Context c) {
        try {
            c.getContentResolver().delete(Calls.CONTENT_URI, null, null);
        } catch (Exception ignored) { }
    }

    public static void deleteForNumber(Context c, String number) {
        List<Entry> l = forNumber(c, number);
        long[] ids = new long[l.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = l.get(i).id;
        delete(c, ids);
    }

    /** Clears the "new" flag on missed calls so the system badge is removed. */
    public static void markMissedSeen(Context c) {
        if (!Perms.has(c, android.Manifest.permission.WRITE_CALL_LOG)) return;
        try {
            ContentValues v = new ContentValues();
            v.put(Calls.NEW, 0);
            v.put(Calls.IS_READ, 1);
            c.getContentResolver().update(Calls.CONTENT_URI, v,
                    Calls.NEW + "=1 AND " + Calls.TYPE + "=" + Calls.MISSED_TYPE, null);
        } catch (Exception ignored) { }
    }

    public static String lastOutgoing(Context c) {
        try {
            return Calls.getLastOutgoingCall(c);
        } catch (Exception e) {
            return null;
        }
    }
}
