package com.kushal.odialer.data;

import android.accounts.AccountManager;
import android.accounts.AuthenticatorDescription;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import android.telephony.PhoneNumberUtils;
import android.text.TextUtils;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Actions that messaging apps (WhatsApp, WhatsApp Business, Telegram, Signal, Meet, …) publish
 * into the system contacts database for numbers that use them. This is the same data the stock
 * Contacts app uses to show "Message / Voice call / Video call" for a contact.
 */
public final class Messengers {
    public static final int KIND_MESSAGE = 0;
    public static final int KIND_VOICE = 1;
    public static final int KIND_VIDEO = 2;

    public static final String WHATSAPP = "com.whatsapp";
    public static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";
    public static final int WHATSAPP_GREEN = 0xFF25D366;

    private Messengers() {}

    public static final class Action {
        public long dataId;
        public String mimeType;
        public String accountType;   // usually the app's package name
        public String appName;
        public int color;
        public int kind;
        public String number;        // digits of the number the action is for (may be empty)
        public String label;         // e.g. "Voice call +91 98765 43210"

        public boolean isWhatsApp() { return WHATSAPP.equals(accountType) || WHATSAPP_BUSINESS.equals(accountType); }
    }

    private static final Set<String> STANDARD = new HashSet<>();
    static {
        String[] std = {CommonDataKinds.Phone.CONTENT_ITEM_TYPE, CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, CommonDataKinds.Photo.CONTENT_ITEM_TYPE,
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE, CommonDataKinds.Im.CONTENT_ITEM_TYPE,
                CommonDataKinds.Nickname.CONTENT_ITEM_TYPE, CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE, CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE,
                CommonDataKinds.Website.CONTENT_ITEM_TYPE, CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                CommonDataKinds.Relation.CONTENT_ITEM_TYPE, CommonDataKinds.SipAddress.CONTENT_ITEM_TYPE,
                CommonDataKinds.Identity.CONTENT_ITEM_TYPE};
        Collections.addAll(STANDARD, std);
    }

    private static final Map<String, String> KNOWN_NAMES = new HashMap<>();
    private static final Map<String, Integer> KNOWN_COLORS = new HashMap<>();
    static {
        KNOWN_NAMES.put(WHATSAPP, "WhatsApp");
        KNOWN_NAMES.put(WHATSAPP_BUSINESS, "WhatsApp Business");
        KNOWN_NAMES.put("org.telegram.messenger", "Telegram");
        KNOWN_NAMES.put("org.thoughtcrime.securesms", "Signal");
        KNOWN_NAMES.put("com.google.android.apps.tachyon", "Google Meet");
        KNOWN_NAMES.put("com.viber.voip", "Viber");
        KNOWN_NAMES.put("jp.naver.line.android", "LINE");
        KNOWN_NAMES.put("com.skype.raider", "Skype");
        KNOWN_COLORS.put(WHATSAPP, WHATSAPP_GREEN);
        KNOWN_COLORS.put(WHATSAPP_BUSINESS, WHATSAPP_GREEN);
        KNOWN_COLORS.put("org.telegram.messenger", 0xFF2AABEE);
        KNOWN_COLORS.put("org.thoughtcrime.securesms", 0xFF3A76F0);
        KNOWN_COLORS.put("com.google.android.apps.tachyon", 0xFF1A73E8);
        KNOWN_COLORS.put("com.viber.voip", 0xFF7360F2);
    }

    /** All messenger actions for a contact, grouped by app, then number, then message/voice/video. */
    public static List<Action> forContact(Context c, long contactId) {
        List<Action> out = new ArrayList<>();
        if (contactId < 0) return out;
        Map<Long, String> rawAccount = new HashMap<>();
        Cursor rc = null;
        try {
            rc = c.getContentResolver().query(RawContacts.CONTENT_URI, new String[]{RawContacts._ID, RawContacts.ACCOUNT_TYPE},
                    RawContacts.CONTACT_ID + "=? AND " + RawContacts.DELETED + "=0", new String[]{String.valueOf(contactId)}, null);
            if (rc != null) while (rc.moveToNext()) rawAccount.put(rc.getLong(0), rc.getString(1));
        } catch (Exception ignored) {
        } finally {
            if (rc != null) rc.close();
        }
        Cursor cu = null;
        try {
            cu = c.getContentResolver().query(Data.CONTENT_URI,
                    new String[]{Data._ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA3},
                    Data.CONTACT_ID + "=?", new String[]{String.valueOf(contactId)}, null);
            if (cu != null) while (cu.moveToNext()) {
                String mime = cu.getString(2);
                if (mime == null || STANDARD.contains(mime) || !mime.startsWith("vnd.android.cursor.item/")) continue;
                String acct = rawAccount.get(cu.getLong(1));
                if (acct == null || acct.startsWith("com.google") && !"com.google.android.apps.tachyon".equals(acct)) continue;
                Action a = new Action();
                a.dataId = cu.getLong(0);
                a.mimeType = mime;
                a.accountType = acct;
                a.kind = kindOf(mime);
                String d1 = cu.getString(3);
                String d3 = cu.getString(4);
                a.number = numberFrom(d1, d3);
                a.appName = appName(c, acct);
                Integer col = KNOWN_COLORS.get(acct);
                a.color = col != null ? col : 0;
                a.label = !TextUtils.isEmpty(d3) ? d3 : defaultLabel(c, a);
                out.add(a);
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        // De-duplicate (some apps write a row per raw contact) and sort.
        Set<String> seen = new HashSet<>();
        List<Action> uniq = new ArrayList<>();
        for (Action a : out) if (seen.add(a.accountType + "|" + a.mimeType + "|" + Fmt.key(a.number))) uniq.add(a);
        Collections.sort(uniq, new Comparator<Action>() {
            @Override
            public int compare(Action x, Action y) {
                int r = rank(x.accountType) - rank(y.accountType);
                if (r != 0) return r;
                r = x.accountType.compareTo(y.accountType);
                if (r != 0) return r;
                r = Fmt.key(x.number).compareTo(Fmt.key(y.number));
                if (r != 0) return r;
                return x.kind - y.kind;
            }
        });
        return uniq;
    }

    /** Only the actions for the given number (all of the contact's actions if none match the number exactly). */
    public static List<Action> forNumber(Context c, long contactId, String number) {
        List<Action> all = forContact(c, contactId);
        if (TextUtils.isEmpty(number)) return all;
        List<Action> match = new ArrayList<>();
        for (Action a : all) if (TextUtils.isEmpty(a.number) || Fmt.same(a.number, number)) match.add(a);
        return match;
    }

    private static int rank(String acct) {
        if (WHATSAPP.equals(acct)) return 0;
        if (WHATSAPP_BUSINESS.equals(acct)) return 1;
        return 2;
    }

    private static int kindOf(String mime) {
        String m = mime.toLowerCase(Locale.ROOT);
        if (m.contains("video")) return KIND_VIDEO;
        if (m.contains("call") || m.contains("voip") || m.contains("audio")) return KIND_VOICE;
        return KIND_MESSAGE;
    }

    private static String numberFrom(String d1, String d3) {
        if (d1 != null) {
            String user = d1.contains("@") ? d1.substring(0, d1.indexOf('@')) : d1;
            String digits = user.replaceAll("[^0-9+]", "");
            if (digits.length() >= 6) return digits.startsWith("+") ? digits : "+" + digits;
        }
        if (d3 != null) {
            String digits = d3.replaceAll("[^0-9+]", "");
            if (digits.length() >= 6) return digits;
        }
        return "";
    }

    private static String defaultLabel(Context c, Action a) {
        int res = a.kind == KIND_VIDEO ? R.string.wa_video_call : a.kind == KIND_VOICE ? R.string.wa_voice_call : R.string.wa_message;
        String s = c.getString(res);
        return TextUtils.isEmpty(a.number) ? s : s + " " + a.number;
    }

    private static final Map<String, String> NAME_CACHE = new HashMap<>();

    public static String appName(Context c, String accountType) {
        String known = KNOWN_NAMES.get(accountType);
        if (known != null) return known;
        synchronized (NAME_CACHE) {
            if (NAME_CACHE.containsKey(accountType)) return NAME_CACHE.get(accountType);
        }
        String name = null;
        PackageManager pm = c.getPackageManager();
        try {
            for (AuthenticatorDescription d : AccountManager.get(c).getAuthenticatorTypes()) {
                if (accountType.equals(d.type)) {
                    name = pm.getApplicationLabel(pm.getApplicationInfo(d.packageName, 0)).toString();
                    break;
                }
            }
        } catch (Exception ignored) { }
        if (name == null) {
            try { name = pm.getApplicationLabel(pm.getApplicationInfo(accountType, 0)).toString(); } catch (Exception ignored) { }
        }
        if (name == null) name = accountType;
        synchronized (NAME_CACHE) { NAME_CACHE.put(accountType, name); }
        return name;
    }

    public static boolean isInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** WhatsApp or WhatsApp Business package that is installed, or null. */
    public static String whatsAppPackage(Context c) {
        if (isInstalled(c, WHATSAPP)) return WHATSAPP;
        if (isInstalled(c, WHATSAPP_BUSINESS)) return WHATSAPP_BUSINESS;
        return null;
    }

    /** Opens the messenger action (chat / voice call / video call) exactly like the Contacts app does. */
    public static void launch(Context c, Action a) {
        Uri uri = ContentUris.withAppendedId(Data.CONTENT_URI, a.dataId);
        Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mimeType).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
            return;
        } catch (ActivityNotFoundException e) {
            // fall through
        } catch (SecurityException e) {
            // fall through
        }
        try {
            c.startActivity(i.setPackage(a.accountType));
            return;
        } catch (Exception ignored) { }
        if (a.isWhatsApp() && a.kind == KIND_MESSAGE && !TextUtils.isEmpty(a.number)) {
            openWhatsAppChat(c, a.number, a.accountType);
        } else {
            Ui.toast(c, R.string.wa_not_available);
        }
    }

    /** Opens a WhatsApp chat with any number, saved in contacts or not. */
    public static boolean openWhatsAppChat(Context c, String number, String pkg) {
        String e164 = toE164(c, number);
        if (e164 == null) { Ui.toast(c, R.string.no_number); return false; }
        if (pkg == null) pkg = whatsAppPackage(c);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=" + e164.replace("+", "")))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (pkg != null) i.setPackage(pkg);
        try {
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            try {
                c.startActivity(i.setPackage(null));
                return true;
            } catch (Exception e2) {
                Ui.toast(c, R.string.wa_not_installed);
                return false;
            }
        }
    }

    /** Number in international format (+countrycode…), or null if it cannot be determined. */
    public static String toE164(Context c, String number) {
        if (TextUtils.isEmpty(number)) return null;
        String n = number.replaceAll("[^0-9+]", "");
        if (n.lastIndexOf('+') > 0) n = n.replace("+", "");
        if (n.length() < 5) return null;
        if (n.startsWith("+")) return n;
        if (n.startsWith("00")) return "+" + n.substring(2);
        String e = PhoneNumberUtils.formatNumberToE164(n, Fmt.country(c));
        if (!TextUtils.isEmpty(e)) return e;
        return n.length() > 10 ? "+" + n : null;
    }

    public static int iconFor(int kind) {
        if (kind == KIND_VIDEO) return R.drawable.ic_videocam;
        if (kind == KIND_VOICE) return R.drawable.ic_call;
        return R.drawable.ic_message;
    }

    /** True if the contact (by id) has any WhatsApp rows. */
    public static boolean hasWhatsApp(List<Action> list) {
        for (Action a : list) if (a.isWhatsApp()) return true;
        return false;
    }

    /** Contacts content URI for a contact, for convenience. */
    public static Uri contactUri(long id) {
        return ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id);
    }
}
