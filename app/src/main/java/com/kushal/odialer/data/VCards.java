package com.kushal.odialer.data;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.text.TextUtils;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Import and export of contacts as vCard (.vcf) files. */
public final class VCards {
    private VCards() {}

    /** Writes every contact to {@code out}. Returns the number of contacts exported, or -1 on error. */
    public static int exportAll(Context c, Uri out) {
        List<String> keys = new ArrayList<>();
        for (ContactsRepo.Contact ct : ContactsRepo.load(c)) if (!TextUtils.isEmpty(ct.lookupKey)) keys.add(ct.lookupKey);
        OutputStream os = null;
        int done = 0;
        try {
            os = c.getContentResolver().openOutputStream(out, "wt");
            if (os == null) return -1;
            byte[] buf = new byte[16 * 1024];
            for (int i = 0; i < keys.size(); i += 40) {
                List<String> chunk = keys.subList(i, Math.min(keys.size(), i + 40));
                Uri uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI,
                        Uri.encode(TextUtils.join(":", chunk)));
                AssetFileDescriptor fd = null;
                InputStream in = null;
                try {
                    fd = c.getContentResolver().openAssetFileDescriptor(uri, "r");
                    if (fd == null) continue;
                    in = fd.createInputStream();
                    int n;
                    while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
                    done += chunk.size();
                } finally {
                    if (in != null) try { in.close(); } catch (Exception ignored) { }
                    if (fd != null) try { fd.close(); } catch (Exception ignored) { }
                }
            }
            return done;
        } catch (Exception e) {
            return -1;
        } finally {
            if (os != null) try { os.close(); } catch (Exception ignored) { }
        }
    }

    /** Parses a .vcf file and saves each card as a new contact. Returns the number imported, or -1. */
    public static int importFile(Context c, Uri file) {
        List<ContactsRepo.Edit> cards;
        InputStream in = null;
        try {
            in = c.getContentResolver().openInputStream(file);
            if (in == null) return -1;
            cards = parse(in);
        } catch (Exception e) {
            return -1;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
        int n = 0;
        for (ContactsRepo.Edit e : cards) if (ContactsRepo.create(c, e) >= 0) n++;
        ContactsRepo.invalidate();
        return n;
    }

    static List<ContactsRepo.Edit> parse(InputStream in) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        // Unfold lines (RFC 6350 folding and quoted-printable soft breaks).
        List<String> lines = new ArrayList<>();
        String line;
        StringBuilder cur = null;
        while ((line = r.readLine()) != null) {
            if (cur != null && (line.startsWith(" ") || line.startsWith("\t"))) {
                cur.append(line.substring(1));
                continue;
            }
            if (cur != null && cur.length() > 0 && cur.charAt(cur.length() - 1) == '='
                    && cur.toString().toUpperCase(Locale.ROOT).contains("QUOTED-PRINTABLE")) {
                cur.setLength(cur.length() - 1);
                cur.append(line);
                continue;
            }
            if (cur != null) lines.add(cur.toString());
            cur = new StringBuilder(line);
        }
        if (cur != null) lines.add(cur.toString());

        List<ContactsRepo.Edit> out = new ArrayList<>();
        ContactsRepo.Edit e = null;
        String structured = null;
        for (String l : lines) {
            int colon = l.indexOf(':');
            if (colon < 0) continue;
            String head = l.substring(0, colon);
            String value = l.substring(colon + 1);
            String upper = head.toUpperCase(Locale.ROOT);
            int semi = upper.indexOf(';');
            int dot = upper.indexOf('.');
            if (dot >= 0 && (semi < 0 || dot < semi)) upper = upper.substring(dot + 1); // strip "item1." group prefix
            String prop = upper.contains(";") ? upper.substring(0, upper.indexOf(';')) : upper;
            if (upper.contains("QUOTED-PRINTABLE")) value = decodeQp(value, charsetOf(upper));
            if ("BEGIN".equals(prop) && value.trim().equalsIgnoreCase("VCARD")) {
                e = new ContactsRepo.Edit();
                structured = null;
            } else if (e == null) {
                continue;
            } else if ("END".equals(prop)) {
                if (TextUtils.isEmpty(e.name) && structured != null) e.name = structured;
                if (!TextUtils.isEmpty(e.name) || !e.phones.isEmpty() || !e.emails.isEmpty()) out.add(e);
                e = null;
            } else if ("FN".equals(prop)) {
                e.name = unescape(value).trim();
            } else if ("N".equals(prop)) {
                String[] p = value.split(";", -1);
                StringBuilder sb = new StringBuilder();
                String[] order = {p.length > 3 ? p[3] : "", p.length > 1 ? p[1] : "", p.length > 2 ? p[2] : "", p[0], p.length > 4 ? p[4] : ""};
                for (String s : order) if (!TextUtils.isEmpty(s.trim())) { if (sb.length() > 0) sb.append(' '); sb.append(unescape(s).trim()); }
                if (sb.length() > 0) structured = sb.toString();
            } else if ("TEL".equals(prop)) {
                String num = value.replace("tel:", "").trim();
                if (!TextUtils.isEmpty(num)) e.phones.add(new String[]{num, String.valueOf(phoneType(upper))});
            } else if ("EMAIL".equals(prop)) {
                if (!TextUtils.isEmpty(value.trim())) e.emails.add(value.trim());
            } else if ("ORG".equals(prop)) {
                String org = unescape(value.split(";", -1)[0]).trim();
                if (!TextUtils.isEmpty(org)) e.company = org;
            }
        }
        return out;
    }

    private static int phoneType(String head) {
        if (head.contains("CELL") || head.contains("MOBILE")) return Phone.TYPE_MOBILE;
        if (head.contains("FAX")) return head.contains("HOME") ? Phone.TYPE_FAX_HOME : Phone.TYPE_FAX_WORK;
        if (head.contains("WORK")) return Phone.TYPE_WORK;
        if (head.contains("HOME")) return Phone.TYPE_HOME;
        if (head.contains("MAIN") || head.contains("PREF")) return Phone.TYPE_MAIN;
        if (head.contains("PAGER")) return Phone.TYPE_PAGER;
        return Phone.TYPE_MOBILE;
    }

    private static String charsetOf(String head) {
        int i = head.indexOf("CHARSET=");
        if (i < 0) return "UTF-8";
        String cs = head.substring(i + 8);
        int end = cs.indexOf(';');
        return end >= 0 ? cs.substring(0, end) : cs;
    }

    private static String decodeQp(String s, String charset) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '=' && i + 2 < s.length()) {
                try {
                    bo.write(Integer.parseInt(s.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (Exception ignored) { }
            }
            bo.write((byte) ch);
        }
        try {
            return new String(bo.toByteArray(), Charset.forName(charset));
        } catch (Exception e) {
            return new String(bo.toByteArray());
        }
    }

    private static String unescape(String s) {
        String bs = String.valueOf((char) 92);
        return s.replace(bs + ",", ",").replace(bs + ";", ";").replace(bs + "n", " ").replace(bs + "N", " ").replace(bs + bs, bs);
    }
}
