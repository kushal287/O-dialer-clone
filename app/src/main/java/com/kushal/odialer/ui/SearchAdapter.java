package com.kushal.odialer.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.CallLogRepo;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.T9;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Smart-dial results shown while typing on the dialpad. */
public class SearchAdapter extends BaseAdapter {
    public static final int ACTION_CREATE = 1, ACTION_ADD = 2, ACTION_SMS = 3;

    public static final class Row {
        int score;
        public int action;
        public long contactId = -1;
        public String name;
        public String number;
        public String photo;
        CharSequence nameText;
        CharSequence numberText;
    }

    private final Context c;
    private final LayoutInflater inf;
    private List<Row> rows = new ArrayList<>();

    public SearchAdapter(Context c) {
        this.c = c;
        this.inf = LayoutInflater.from(c);
    }

    public void set(List<Row> r) {
        rows = r;
        notifyDataSetChanged();
    }

    @Override public int getCount() { return rows.size(); }
    @Override public Row getItem(int p) { return rows.get(p); }
    @Override public long getItemId(int p) { return p; }
    @Override public int getViewTypeCount() { return 2; }
    @Override public int getItemViewType(int p) { return rows.get(p).action != 0 ? 0 : 1; }

    @Override
    public View getView(int pos, View v, ViewGroup parent) {
        Row r = getItem(pos);
        if (r.action != 0) {
            if (v == null) v = inf.inflate(R.layout.item_action, parent, false);
            ImageView icon = v.findViewById(R.id.icon);
            TextView text = v.findViewById(R.id.text);
            if (r.action == ACTION_CREATE) { icon.setImageResource(R.drawable.ic_person_add); text.setText(R.string.create_contact); }
            else if (r.action == ACTION_ADD) { icon.setImageResource(R.drawable.ic_person); text.setText(R.string.add_to_contact); }
            else { icon.setImageResource(R.drawable.ic_message); text.setText(R.string.send_message); }
            return v;
        }
        if (v == null) v = inf.inflate(R.layout.item_contact, parent, false);
        TextView name = v.findViewById(R.id.name);
        TextView sub = v.findViewById(R.id.sub);
        ImageView avatar = v.findViewById(R.id.avatar);
        name.setText(r.nameText);
        sub.setVisibility(View.VISIBLE);
        sub.setText(r.numberText);
        Avatar.bind(avatar, r.contactId >= 0 ? r.name : null, r.photo, r.contactId >= 0 ? r.name : r.number);
        return v;
    }

    /** Runs the T9 / number search. Blocking. */
    public static List<Row> search(Context c, String query, List<ContactsRepo.Contact> contacts, List<CallLogRepo.Entry> recents, boolean t9) {
        List<Row> out = new ArrayList<>();
        String q = digitsOnly(query);
        int accent = c.getColor(R.color.od_accent);
        Set<String> seen = new HashSet<>();
        if (q.length() > 0) {
            for (ContactsRepo.Contact ct : contacts) {
                T9.Match nm = t9 ? T9.matchName(ct.name, q) : null;
                for (ContactsRepo.PhoneNum p : ct.phones) {
                    T9.Match pm = T9.matchNumber(p.number, q);
                    if (nm == null && pm == null) continue;
                    Row r = new Row();
                    r.contactId = ct.id;
                    r.name = ct.name;
                    r.number = p.number;
                    r.photo = ct.photoUri;
                    r.score = Math.min(nm == null ? 99 : nm.score, pm == null ? 99 : pm.score);
                    r.nameText = highlight(ct.name, nm, accent);
                    String label = ContactsRepo.phoneLabel(c, p.type, p.label);
                    CharSequence num = highlight(p.number, pm, accent);
                    r.numberText = TextUtils.concat(label, "  ", num);
                    out.add(r);
                    seen.add(Fmt.key(p.number));
                }
            }
            for (CallLogRepo.Entry e : recents) {
                if (TextUtils.isEmpty(e.number)) continue;
                String k = Fmt.key(e.number);
                if (seen.contains(k)) continue;
                T9.Match pm = T9.matchNumber(e.number, q);
                if (pm == null) continue;
                seen.add(k);
                Row r = new Row();
                r.number = e.number;
                r.name = TextUtils.isEmpty(e.cachedName) ? null : e.cachedName;
                r.score = pm.score + 1;
                r.nameText = r.name != null ? r.name : highlight(e.number, pm, accent);
                r.numberText = r.name != null ? highlight(e.number, pm, accent)
                        : (TextUtils.isEmpty(e.location) ? c.getString(RecentsAdapter.typeText(e.type)) : e.location);
                out.add(r);
            }
            Collections.sort(out, new Comparator<Row>() {
                @Override
                public int compare(Row a, Row b) {
                    if (a.score != b.score) return a.score - b.score;
                    String an = a.name == null ? "~" : a.name, bn = b.name == null ? "~" : b.name;
                    return an.compareToIgnoreCase(bn);
                }
            });
            if (out.size() > 80) out = new ArrayList<>(out.subList(0, 80));
        }
        if (query.length() > 0) {
            out.add(action(ACTION_CREATE));
            out.add(action(ACTION_ADD));
            out.add(action(ACTION_SMS));
        }
        return out;
    }

    private static Row action(int a) {
        Row r = new Row();
        r.action = a;
        return r;
    }

    private static String digitsOnly(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '+' || ch == '*' || ch == '#') sb.append(ch);
        }
        return sb.toString();
    }

    private static CharSequence highlight(String text, T9.Match m, int color) {
        if (text == null) return "";
        if (m == null) return text;
        SpannableString s = new SpannableString(text);
        if (m.marks != null) {
            for (int i = 0; i < m.marks.length && i < text.length(); i++) if (m.marks[i]) mark(s, i, i + 1, color);
        } else if (m.start >= 0 && m.end <= text.length() && m.start < m.end) {
            mark(s, m.start, m.end, color);
        }
        return s;
    }

    private static void mark(SpannableString s, int a, int b, int color) {
        s.setSpan(new ForegroundColorSpan(color), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new StyleSpan(Typeface.BOLD), a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
