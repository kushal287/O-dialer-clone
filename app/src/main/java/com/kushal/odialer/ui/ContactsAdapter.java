package com.kushal.odialer.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Fmt;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Contacts list with favourites and A–Z section headers, or flat search results. */
public class ContactsAdapter extends BaseAdapter {
    private static final class Row {
        String header;
        ContactsRepo.Contact contact;
        String sub;
    }

    private final Context c;
    private final LayoutInflater inf;
    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Integer> sections = new HashMap<>();

    public ContactsAdapter(Context c) {
        this.c = c;
        this.inf = LayoutInflater.from(c);
    }

    public void setAll(List<ContactsRepo.Contact> all) {
        rows.clear();
        sections.clear();
        List<ContactsRepo.Contact> fav = new ArrayList<>();
        for (ContactsRepo.Contact ct : all) if (ct.starred) fav.add(ct);
        if (!fav.isEmpty()) {
            sections.put("★", 0);
            rows.add(header("★  " + c.getString(R.string.favorites)));
            for (ContactsRepo.Contact ct : fav) rows.add(contact(ct, null));
        }
        String cur = null;
        for (ContactsRepo.Contact ct : all) {
            if (!ct.section.equals(cur)) {
                cur = ct.section;
                sections.put(cur, rows.size());
                rows.add(header(cur));
            }
            rows.add(contact(ct, null));
        }
        notifyDataSetChanged();
    }

    public void setResults(List<ContactsRepo.Contact> all, String query) {
        rows.clear();
        sections.clear();
        String q = norm(query);
        String qd = digits(query);
        for (ContactsRepo.Contact ct : all) {
            if (norm(ct.name).contains(q)) {
                rows.add(contact(ct, ct.firstNumber() == null ? null : Fmt.number(c, ct.firstNumber())));
                continue;
            }
            if (qd.length() >= 2) for (ContactsRepo.PhoneNum p : ct.phones) {
                if (digits(p.number).contains(qd)) { rows.add(contact(ct, Fmt.number(c, p.number))); break; }
            }
        }
        notifyDataSetChanged();
    }

    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.getDefault()).trim();
    }

    static String digits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) sb.append(s.charAt(i));
        return sb.toString();
    }

    private static Row header(String h) {
        Row r = new Row();
        r.header = h;
        return r;
    }

    private static Row contact(ContactsRepo.Contact ct, String sub) {
        Row r = new Row();
        r.contact = ct;
        r.sub = sub;
        return r;
    }

    /** Row index for a section letter, falling back to the next available section. */
    public int positionFor(String letter) {
        Integer p = sections.get(letter);
        if (p != null) return p;
        String[] all = com.kushal.odialer.widget.AlphabetIndex.LETTERS;
        boolean after = false;
        for (String l : all) {
            if (l.equals(letter)) after = true;
            else if (after && sections.containsKey(l)) return sections.get(l);
        }
        return -1;
    }

    public int contactCount() {
        int n = 0;
        for (Row r : rows) if (r.contact != null) n++;
        return n;
    }

    @Override public int getCount() { return rows.size(); }
    @Override public ContactsRepo.Contact getItem(int p) { return rows.get(p).contact; }
    @Override public long getItemId(int p) { return p; }
    @Override public int getViewTypeCount() { return 2; }
    @Override public int getItemViewType(int p) { return rows.get(p).header != null ? 0 : 1; }
    @Override public boolean isEnabled(int p) { return rows.get(p).contact != null; }
    @Override public boolean areAllItemsEnabled() { return false; }

    @Override
    public View getView(int pos, View v, ViewGroup parent) {
        Row r = rows.get(pos);
        if (r.header != null) {
            if (v == null) v = inf.inflate(R.layout.item_section, parent, false);
            ((TextView) v).setText(r.header);
            return v;
        }
        if (v == null) v = inf.inflate(R.layout.item_contact, parent, false);
        ContactsRepo.Contact ct = r.contact;
        ((TextView) v.findViewById(R.id.name)).setText(ct.name);
        TextView sub = v.findViewById(R.id.sub);
        sub.setVisibility(TextUtils.isEmpty(r.sub) ? View.GONE : View.VISIBLE);
        sub.setText(r.sub);
        v.findViewById(R.id.star).setVisibility(View.GONE);
        Avatar.bind((ImageView) v.findViewById(R.id.avatar), ct.name, ct.photoUri, ct.name);
        return v;
    }
}
