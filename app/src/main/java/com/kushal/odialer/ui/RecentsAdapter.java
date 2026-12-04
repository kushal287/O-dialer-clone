package com.kushal.odialer.ui;

import android.content.Context;
import android.provider.CallLog.Calls;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.CallLogRepo;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.data.Marks;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Sims;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Grouped call log rows. */
public class RecentsAdapter extends BaseAdapter {
    public interface InfoListener { void onInfo(CallLogRepo.Group g); }

    private final Context c;
    private final LayoutInflater inf;
    private List<CallLogRepo.Group> items = new ArrayList<>();
    private final Set<Long> selected = new HashSet<>();
    private boolean selecting;
    private boolean multiSim;
    private InfoListener info;

    public RecentsAdapter(Context c) {
        this.c = c;
        this.inf = LayoutInflater.from(c);
    }

    public void setInfoListener(InfoListener l) { info = l; }

    public void set(List<CallLogRepo.Group> l) {
        items = l;
        multiSim = Sims.isMultiSim(c);
        Set<Long> keep = new HashSet<>();
        for (CallLogRepo.Group g : l) if (selected.contains(g.first().id)) keep.add(g.first().id);
        selected.retainAll(keep);
        notifyDataSetChanged();
    }

    public void setSelecting(boolean s) {
        selecting = s;
        if (!s) selected.clear();
        notifyDataSetChanged();
    }

    public void toggle(int pos) {
        long id = getItem(pos).first().id;
        if (!selected.remove(id)) selected.add(id);
        notifyDataSetChanged();
    }

    public void selectAll(boolean all) {
        selected.clear();
        if (all) for (CallLogRepo.Group g : items) selected.add(g.first().id);
        notifyDataSetChanged();
    }

    public int selectedCount() { return selected.size(); }

    public long[] selectedIds() {
        List<Long> ids = new ArrayList<>();
        for (CallLogRepo.Group g : items) if (selected.contains(g.first().id)) for (long id : g.ids()) ids.add(id);
        long[] a = new long[ids.size()];
        for (int i = 0; i < a.length; i++) a[i] = ids.get(i);
        return a;
    }

    @Override public int getCount() { return items.size(); }
    @Override public CallLogRepo.Group getItem(int p) { return items.get(p); }
    @Override public long getItemId(int p) { return items.get(p).first().id; }
    @Override public boolean hasStableIds() { return true; }

    /** Name to show for a call log entry. */
    public static String title(Context c, CallLogRepo.Entry e, String name) {
        if (!TextUtils.isEmpty(name)) return name;
        if (e.presentation == Calls.PRESENTATION_RESTRICTED) return c.getString(R.string.private_number);
        if (e.presentation == Calls.PRESENTATION_PAYPHONE) return c.getString(R.string.payphone);
        if (TextUtils.isEmpty(e.number) || e.presentation == Calls.PRESENTATION_UNKNOWN) return c.getString(R.string.unknown);
        return Fmt.number(c, e.number);
    }

    public static int typeIcon(int type) {
        switch (type) {
            case Calls.OUTGOING_TYPE: return R.drawable.ic_call_made;
            case Calls.MISSED_TYPE: return R.drawable.ic_call_missed;
            case Calls.REJECTED_TYPE:
            case Calls.BLOCKED_TYPE: return R.drawable.ic_block;
            case Calls.VOICEMAIL_TYPE: return R.drawable.ic_voicemail;
            default: return R.drawable.ic_call_received;
        }
    }

    public static int typeText(int type) {
        switch (type) {
            case Calls.OUTGOING_TYPE: return R.string.type_outgoing;
            case Calls.MISSED_TYPE: return R.string.type_missed;
            case Calls.REJECTED_TYPE: return R.string.type_rejected;
            case Calls.BLOCKED_TYPE: return R.string.type_blocked;
            case Calls.VOICEMAIL_TYPE: return R.string.type_voicemail;
            case Calls.ANSWERED_EXTERNALLY_TYPE: return R.string.type_answered_elsewhere;
            default: return R.string.type_incoming;
        }
    }

    public static int typeColor(Context c, int type) {
        if (type == Calls.MISSED_TYPE) return c.getColor(R.color.od_red);
        if (type == Calls.OUTGOING_TYPE) return c.getColor(R.color.od_accent);
        if (type == Calls.INCOMING_TYPE) return c.getColor(R.color.od_blue);
        return c.getColor(R.color.od_text2);
    }

    @Override
    public View getView(int pos, View v, ViewGroup parent) {
        if (v == null) v = inf.inflate(R.layout.item_recent, parent, false);
        final CallLogRepo.Group g = getItem(pos);
        CallLogRepo.Entry e = g.first();
        TextView name = v.findViewById(R.id.name);
        TextView count = v.findViewById(R.id.count);
        TextView sub = v.findViewById(R.id.sub);
        TextView time = v.findViewById(R.id.time);
        TextView sim = v.findViewById(R.id.sim);
        ImageView type = v.findViewById(R.id.type_icon);
        ImageView avatar = v.findViewById(R.id.avatar);
        CheckBox check = v.findViewById(R.id.check);
        View infoBtn = v.findViewById(R.id.info);

        String n = g.name();
        name.setText(title(c, e, n));
        boolean missed = e.type == Calls.MISSED_TYPE;
        name.setTextColor(c.getColor(missed ? R.color.od_red : R.color.od_text));
        count.setText(g.count() > 1 ? "(" + g.count() + ")" : "");
        count.setTextColor(c.getColor(missed ? R.color.od_red : R.color.od_text2));

        type.setImageResource(typeIcon(e.type));
        Ui.tint(type, typeColor(c, e.type));

        int slot = multiSim ? Sims.index(c, e.accountId) : 0;
        if (slot > 0) { sim.setVisibility(View.VISIBLE); sim.setText(String.valueOf(slot)); }
        else sim.setVisibility(View.GONE);

        StringBuilder s = new StringBuilder();
        if (g.contact != null) {
            ContactsRepo.PhoneNum p = ContactsRepo.phoneFor(g.contact, e.number);
            if (p != null) s.append(ContactsRepo.phoneLabel(c, p.type, p.label));
        } else if (!TextUtils.isEmpty(e.cachedName)) {
            s.append(ContactsRepo.phoneLabel(c, e.cachedType, e.cachedLabel));
        }
        String mark = g.contact == null && TextUtils.isEmpty(e.cachedName) ? Marks.get(c, e.number) : null;
        if (mark != null) {
            if (s.length() > 0) s.append("  ");
            s.append(mark);
        }
        if (!TextUtils.isEmpty(e.location)) {
            if (s.length() > 0) s.append("  ");
            s.append(e.location);
        }
        if (s.length() == 0) s.append(c.getString(typeText(e.type)));
        sub.setText(s);
        sub.setTextColor(c.getColor(mark != null ? R.color.od_orange : R.color.od_text2));
        time.setText(Fmt.when(c, e.date));

        Avatar.bind(avatar, n, g.photo(), TextUtils.isEmpty(n) ? e.number : n);

        check.setVisibility(selecting ? View.VISIBLE : View.GONE);
        check.setChecked(selected.contains(e.id));
        infoBtn.setVisibility(selecting ? View.GONE : View.VISIBLE);
        infoBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) { if (info != null) info.onInfo(g); }
        });
        return v;
    }
}
