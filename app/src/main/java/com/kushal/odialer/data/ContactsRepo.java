package com.kushal.odialer.data;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Organization;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.PhoneLookup;
import android.provider.ContactsContract.RawContacts;
import android.text.TextUtils;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads and writes the system contacts database. */
public final class ContactsRepo {
    private ContactsRepo() {}

    public static final class PhoneNum {
        public String number;
        public int type;
        public String label;
        public boolean primary;
        public long dataId;
    }

    public static final class EmailAddr {
        public String address;
        public int type;
        public String label;
    }

    public static class Contact {
        public long id;
        public String lookupKey;
        public String name;
        public String sortName;
        public String photoUri;
        public boolean starred;
        public String section = "#";
        public final List<PhoneNum> phones = new ArrayList<>();

        public String firstNumber() {
            if (phones.isEmpty()) return null;
            for (PhoneNum p : phones) if (p.primary) return p.number;
            return phones.get(0).number;
        }
    }

    public static final class Detail extends Contact {
        public long rawContactId = -1;
        public String photoFullUri;
        public String company;
        public String title;
        public final List<EmailAddr> emails = new ArrayList<>();
    }

    /** Result of looking up a phone number. */
    public static final class Info {
        public long contactId;
        public String lookupKey;
        public String name;
        public String photoUri;
        public int type;
        public String label;
    }

    private static final Info NONE = new Info();
    private static final Map<String, Info> LOOKUP = Collections.synchronizedMap(new HashMap<String, Info>());
    private static volatile List<Contact> cache;
    private static volatile Map<String, Contact> index;

    public static void invalidate() {
        cache = null;
        index = null;
        LOOKUP.clear();
    }

    public static List<Contact> cached() { return cache; }

    /** All contacts sorted by name, with their phone numbers. Blocking call. */
    public static List<Contact> load(Context c) {
        List<Contact> cur = cache;
        if (cur != null) return cur;
        List<Contact> out = new ArrayList<>();
        if (!Perms.canReadContacts(c)) return out;
        ContentResolver cr = c.getContentResolver();
        boolean lastFirst = Prefs.nameLastFirst(c);
        boolean sortLast = Prefs.sortLast(c);
        String nameCol = lastFirst ? Contacts.DISPLAY_NAME_ALTERNATIVE : Contacts.DISPLAY_NAME_PRIMARY;
        String sortNameCol = sortLast ? Contacts.DISPLAY_NAME_ALTERNATIVE : Contacts.DISPLAY_NAME_PRIMARY;
        String sortCol = sortLast ? Contacts.SORT_KEY_ALTERNATIVE : Contacts.SORT_KEY_PRIMARY;
        Map<Long, Contact> byId = new LinkedHashMap<>();
        Cursor cu = null;
        try {
            cu = cr.query(Contacts.CONTENT_URI,
                    new String[]{Contacts._ID, Contacts.LOOKUP_KEY, nameCol, sortNameCol, Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED},
                    null, null, sortCol + " COLLATE LOCALIZED ASC");
            if (cu != null) {
                while (cu.moveToNext()) {
                    Contact ct = new Contact();
                    ct.id = cu.getLong(0);
                    ct.lookupKey = cu.getString(1);
                    ct.name = cu.getString(2);
                    ct.sortName = cu.getString(3);
                    ct.photoUri = cu.getString(4);
                    ct.starred = cu.getInt(5) != 0;
                    if (TextUtils.isEmpty(ct.name)) ct.name = c.getString(R.string.unknown);
                    ct.section = Fmt.section(ct.sortName == null ? ct.name : ct.sortName);
                    byId.put(ct.id, ct);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        try {
            cu = cr.query(Phone.CONTENT_URI,
                    new String[]{Phone.CONTACT_ID, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY, Phone._ID},
                    null, null, Phone.IS_SUPER_PRIMARY + " DESC");
            if (cu != null) {
                Map<Long, Set<String>> seen = new HashMap<>();
                while (cu.moveToNext()) {
                    Contact ct = byId.get(cu.getLong(0));
                    String num = cu.getString(1);
                    if (ct == null || TextUtils.isEmpty(num)) continue;
                    Set<String> s = seen.get(ct.id);
                    if (s == null) { s = new HashSet<>(); seen.put(ct.id, s); }
                    if (!s.add(Fmt.key(num))) continue;
                    PhoneNum p = new PhoneNum();
                    p.number = num;
                    p.type = cu.getInt(2);
                    p.label = cu.getString(3);
                    p.primary = cu.getInt(4) != 0;
                    p.dataId = cu.getLong(5);
                    ct.phones.add(p);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        out.addAll(byId.values());
        // Letters first, then "#"
        List<Contact> letters = new ArrayList<>(), others = new ArrayList<>();
        for (Contact ct : out) (ct.section.equals("#") ? others : letters).add(ct);
        letters.addAll(others);
        cache = letters;
        return letters;
    }

    /** Map from number key to contact, for fast caller-name resolution in lists. */
    public static Map<String, Contact> index(Context c) {
        Map<String, Contact> idx = index;
        if (idx != null) return idx;
        idx = new HashMap<>();
        for (Contact ct : load(c)) for (PhoneNum p : ct.phones) {
            String k = Fmt.key(p.number);
            if (!idx.containsKey(k)) idx.put(k, ct);
        }
        index = idx;
        return idx;
    }

    public static PhoneNum phoneFor(Contact ct, String number) {
        if (ct == null) return null;
        for (PhoneNum p : ct.phones) if (Fmt.same(p.number, number)) return p;
        return null;
    }

    /** Looks up a number via PhoneLookup. Blocking, cached. Returns null when unknown. */
    public static Info lookup(Context c, String number) {
        if (TextUtils.isEmpty(number) || !Perms.canReadContacts(c)) return null;
        String k = Fmt.key(number);
        Info cached = LOOKUP.get(k);
        if (cached != null) return cached == NONE ? null : cached;
        Info info = null;
        Cursor cu = null;
        try {
            Uri uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            cu = c.getContentResolver().query(uri, new String[]{PhoneLookup._ID, PhoneLookup.LOOKUP_KEY,
                    PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI, PhoneLookup.TYPE, PhoneLookup.LABEL}, null, null, null);
            if (cu != null && cu.moveToFirst()) {
                info = new Info();
                info.contactId = cu.getLong(0);
                info.lookupKey = cu.getString(1);
                info.name = cu.getString(2);
                info.photoUri = cu.getString(3);
                info.type = cu.getInt(4);
                info.label = cu.getString(5);
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        LOOKUP.put(k, info == null ? NONE : info);
        return info;
    }

    public static Detail detail(Context c, long contactId) {
        if (!Perms.canReadContacts(c)) return null;
        ContentResolver cr = c.getContentResolver();
        Detail d = null;
        Cursor cu = null;
        boolean lastFirst = Prefs.nameLastFirst(c);
        try {
            cu = cr.query(Uri.withAppendedPath(Contacts.CONTENT_URI, String.valueOf(contactId)),
                    new String[]{Contacts._ID, Contacts.LOOKUP_KEY, lastFirst ? Contacts.DISPLAY_NAME_ALTERNATIVE : Contacts.DISPLAY_NAME_PRIMARY,
                            Contacts.PHOTO_THUMBNAIL_URI, Contacts.PHOTO_URI, Contacts.STARRED}, null, null, null);
            if (cu != null && cu.moveToFirst()) {
                d = new Detail();
                d.id = cu.getLong(0);
                d.lookupKey = cu.getString(1);
                d.name = cu.getString(2);
                d.photoUri = cu.getString(3);
                d.photoFullUri = cu.getString(4);
                d.starred = cu.getInt(5) != 0;
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        if (d == null) return null;
        if (TextUtils.isEmpty(d.name)) d.name = c.getString(R.string.unknown);
        try {
            cu = cr.query(Data.CONTENT_URI, new String[]{Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.RAW_CONTACT_ID,
                            Data.IS_SUPER_PRIMARY, Data._ID, Data.DATA4},
                    Data.CONTACT_ID + "=?", new String[]{String.valueOf(contactId)}, Data.IS_SUPER_PRIMARY + " DESC");
            Set<String> seen = new HashSet<>();
            if (cu != null) while (cu.moveToNext()) {
                String mime = cu.getString(0);
                if (d.rawContactId < 0) d.rawContactId = cu.getLong(4);
                if (Phone.CONTENT_ITEM_TYPE.equals(mime)) {
                    String num = cu.getString(1);
                    if (TextUtils.isEmpty(num) || !seen.add(Fmt.key(num))) continue;
                    PhoneNum p = new PhoneNum();
                    p.number = num;
                    p.type = cu.getInt(2);
                    p.label = cu.getString(3);
                    p.primary = cu.getInt(5) != 0;
                    p.dataId = cu.getLong(6);
                    d.phones.add(p);
                } else if (Email.CONTENT_ITEM_TYPE.equals(mime)) {
                    EmailAddr e = new EmailAddr();
                    e.address = cu.getString(1);
                    e.type = cu.getInt(2);
                    e.label = cu.getString(3);
                    if (!TextUtils.isEmpty(e.address)) d.emails.add(e);
                } else if (Organization.CONTENT_ITEM_TYPE.equals(mime)) {
                    d.company = cu.getString(1);
                    d.title = cu.getString(7);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return d;
    }

    public static String phoneLabel(Context c, int type, String label) {
        if (type == Phone.TYPE_CUSTOM && !TextUtils.isEmpty(label)) return label;
        switch (type) {
            case Phone.TYPE_MOBILE: return c.getString(R.string.label_mobile);
            case Phone.TYPE_HOME: return c.getString(R.string.label_home);
            case Phone.TYPE_WORK:
            case Phone.TYPE_WORK_MOBILE: return c.getString(R.string.label_work);
            case Phone.TYPE_MAIN: return c.getString(R.string.label_main);
            default:
                CharSequence s = Phone.getTypeLabel(c.getResources(), type, label);
                return s == null ? c.getString(R.string.label_other) : s.toString();
        }
    }

    public static void setStarred(Context c, long contactId, boolean starred) {
        ContentValues v = new ContentValues();
        v.put(Contacts.STARRED, starred ? 1 : 0);
        try {
            c.getContentResolver().update(Uri.withAppendedPath(Contacts.CONTENT_URI, String.valueOf(contactId)), v, null, null);
        } catch (Exception ignored) { }
        invalidate();
    }

    public static boolean delete(Context c, long contactId) {
        try {
            int n = c.getContentResolver().delete(Uri.withAppendedPath(Contacts.CONTENT_URI, String.valueOf(contactId)), null, null);
            invalidate();
            return n > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** The contact's custom ringtone URI, or null for the default ringtone. */
    public static String ringtone(Context c, long contactId) {
        android.database.Cursor cu = null;
        try {
            cu = c.getContentResolver().query(android.content.ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId),
                    new String[]{Contacts.CUSTOM_RINGTONE}, null, null, null);
            if (cu != null && cu.moveToFirst()) return cu.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return null;
    }

    public static boolean setRingtone(Context c, long contactId, String uri) {
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(Contacts.CUSTOM_RINGTONE, uri);
            return c.getContentResolver().update(android.content.ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId), v, null, null) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** Values used by the editor. */
    public static final class Edit {
        public String name;
        public String company;
        public final List<String[]> phones = new ArrayList<>(); // number, type
        public final List<String> emails = new ArrayList<>();
    }

    /** Creates a new local contact. Returns new contact id or -1. */
    public static long create(Context c, Edit e) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, null)
                .withValue(RawContacts.ACCOUNT_NAME, null)
                .build());
        addData(ops, -1, e);
        try {
            android.content.ContentProviderResult[] res = c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            invalidate();
            if (res.length > 0 && res[0].uri != null) {
                long rawId = Long.parseLong(res[0].uri.getLastPathSegment());
                return contactIdForRaw(c, rawId);
            }
        } catch (Exception ignored) { }
        return -1;
    }

    /** Replaces name, phones, emails and company of an existing raw contact. */
    public static boolean update(Context c, long rawContactId, Edit e) {
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        String sel = Data.RAW_CONTACT_ID + "=? AND " + Data.MIMETYPE + " IN (?,?,?,?)";
        ops.add(ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection(sel, new String[]{String.valueOf(rawContactId), StructuredName.CONTENT_ITEM_TYPE,
                        Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE})
                .build());
        addData(ops, rawContactId, e);
        try {
            c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
            invalidate();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private static void addData(ArrayList<ContentProviderOperation> ops, long rawId, Edit e) {
        if (!TextUtils.isEmpty(e.name)) {
            ops.add(dataOp(rawId).withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(StructuredName.DISPLAY_NAME, e.name).build());
        }
        for (String[] p : e.phones) {
            if (TextUtils.isEmpty(p[0])) continue;
            ops.add(dataOp(rawId).withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER, p[0]).withValue(Phone.TYPE, Integer.parseInt(p[1])).build());
        }
        for (String m : e.emails) {
            if (TextUtils.isEmpty(m)) continue;
            ops.add(dataOp(rawId).withValue(Data.MIMETYPE, Email.CONTENT_ITEM_TYPE)
                    .withValue(Email.ADDRESS, m).withValue(Email.TYPE, Email.TYPE_HOME).build());
        }
        if (!TextUtils.isEmpty(e.company)) {
            ops.add(dataOp(rawId).withValue(Data.MIMETYPE, Organization.CONTENT_ITEM_TYPE)
                    .withValue(Organization.COMPANY, e.company).build());
        }
    }

    private static ContentProviderOperation.Builder dataOp(long rawId) {
        ContentProviderOperation.Builder b = ContentProviderOperation.newInsert(Data.CONTENT_URI);
        if (rawId < 0) b.withValueBackReference(Data.RAW_CONTACT_ID, 0);
        else b.withValue(Data.RAW_CONTACT_ID, rawId);
        return b;
    }

    private static long contactIdForRaw(Context c, long rawId) {
        Cursor cu = null;
        try {
            cu = c.getContentResolver().query(Uri.withAppendedPath(RawContacts.CONTENT_URI, String.valueOf(rawId)),
                    new String[]{RawContacts.CONTACT_ID}, null, null, null);
            if (cu != null && cu.moveToFirst()) return cu.getLong(0);
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return -1;
    }
}
