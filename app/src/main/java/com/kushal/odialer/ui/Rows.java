package com.kushal.odialer.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Ui;

/** Builds ColorOS-style grouped list rows inside rounded cards. */
public final class Rows {
    private Rows() {}

    public static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Ui.dp(c, 16));
        lp.setMarginEnd(Ui.dp(c, 16));
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView section(Context c, CharSequence text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(c.getColor(R.color.od_text2));
        t.setPaddingRelative(Ui.dp(c, 28), Ui.dp(c, 20), Ui.dp(c, 28), Ui.dp(c, 8));
        return t;
    }

    public static View row(Context c, int icon, CharSequence title, CharSequence summary, View.OnClickListener l) {
        View v = LayoutInflater.from(c).inflate(R.layout.row, null, false);
        ImageView iv = v.findViewById(R.id.row_icon);
        if (icon != 0) { iv.setImageResource(icon); iv.setVisibility(View.VISIBLE); }
        ((TextView) v.findViewById(R.id.row_title)).setText(title);
        setSummary(v, summary);
        if (l != null) v.setOnClickListener(l);
        else v.setBackground(null);
        return v;
    }

    public static View chevronRow(Context c, CharSequence title, CharSequence summary, View.OnClickListener l) {
        View v = row(c, 0, title, summary, l);
        ImageView ch = new ImageView(c);
        ch.setImageResource(R.drawable.ic_chevron_right);
        Ui.tint(ch, c.getColor(R.color.od_text3));
        ((FrameLayout) v.findViewById(R.id.row_end)).addView(ch, new FrameLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
        return v;
    }

    public static View switchRow(Context c, CharSequence title, CharSequence summary, boolean checked,
                                 final CompoundButton.OnCheckedChangeListener l) {
        View v = row(c, 0, title, summary, null);
        final Switch sw = new Switch(c);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(l);
        ((FrameLayout) v.findViewById(R.id.row_end)).addView(sw);
        v.setBackgroundResource(R.drawable.ripple_card_row);
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) { sw.toggle(); }
        });
        v.setTag(sw);
        return v;
    }

    public static ImageButton endButton(View row, int icon, View.OnClickListener l) {
        Context c = row.getContext();
        ImageButton b = new ImageButton(c);
        b.setImageResource(icon);
        b.setBackgroundResource(R.drawable.ripple_circle);
        Ui.tint(b, c.getColor(R.color.od_accent));
        b.setOnClickListener(l);
        ((FrameLayout) row.findViewById(R.id.row_end)).addView(b, new FrameLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        return b;
    }

    public static void setSummary(View row, CharSequence s) {
        TextView sum = row.findViewById(R.id.row_summary);
        sum.setText(s);
        sum.setVisibility(TextUtils.isEmpty(s) ? View.GONE : View.VISIBLE);
    }

    public static void setTitleColor(View row, int color) {
        ((TextView) row.findViewById(R.id.row_title)).setTextColor(color);
    }

    public static void setIconTint(View row, int color) {
        Ui.tint((ImageView) row.findViewById(R.id.row_icon), color);
    }

    /** Adds a row to a card, inserting a hairline divider between rows. */
    public static void add(LinearLayout card, View row) {
        Context c = card.getContext();
        if (card.getChildCount() > 0) {
            View d = new View(c);
            d.setBackgroundColor(c.getColor(R.color.od_divider));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(c, 0.5f)));
            lp.setMarginStart(Ui.dp(c, 16));
            lp.setMarginEnd(Ui.dp(c, 16));
            card.addView(d, lp);
        }
        card.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public static View action(Context c, int icon, int label, View.OnClickListener l) {
        View v = LayoutInflater.from(c).inflate(R.layout.action_button, null, false);
        ((ImageView) v.findViewById(R.id.action_icon)).setImageResource(icon);
        ((TextView) v.findViewById(R.id.action_label)).setText(label);
        v.findViewById(R.id.action_circle).setOnClickListener(l);
        return v;
    }
}
