package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

import java.util.List;

/** Edit the canned SMS replies offered when declining a call. */
public class QuickResponsesActivity extends BaseActivity {
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scroll);
        setupToolbar(R.string.title_quick_responses);
        container = findViewById(R.id.container);
        View fab = findViewById(R.id.fab);
        fab.setVisibility(View.VISIBLE);
        fab.setContentDescription(getString(R.string.add_response));
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { edit(-1); }
        });
        LinearLayout actions = findViewById(R.id.toolbar_actions);
        ImageButton reset = new ImageButton(this);
        reset.setImageResource(R.drawable.ic_history);
        reset.setBackgroundResource(R.drawable.ripple_circle);
        reset.setContentDescription(getString(R.string.reset_defaults));
        Ui.tint(reset, getColor(R.color.od_icon));
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(QuickResponsesActivity.this)
                        .setMessage(R.string.reset_defaults_q)
                        .setPositiveButton(R.string.reset_defaults, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                Prefs.setQuickResponses(QuickResponsesActivity.this, null);
                                load();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            }
        });
        actions.addView(reset, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        load();
    }

    private void load() {
        container.removeAllViews();
        List<String> list = Prefs.quickResponses(this);
        View sp = new View(this);
        container.addView(sp, new LinearLayout.LayoutParams(1, Ui.dp(this, 12)));
        LinearLayout card = Rows.card(this);
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            View row = Rows.row(this, R.drawable.ic_message, list.get(i), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { edit(idx); }
            });
            ImageButton del = Rows.endButton(row, R.drawable.ic_close, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<String> l = Prefs.quickResponses(QuickResponsesActivity.this);
                    if (idx < l.size()) l.remove(idx);
                    Prefs.setQuickResponses(QuickResponsesActivity.this, l);
                    load();
                }
            });
            Ui.tint(del, getColor(R.color.od_text2));
            del.setContentDescription(getString(R.string.delete));
            Rows.add(card, row);
        }
        if (!list.isEmpty()) container.addView(card);
        View empty = findViewById(R.id.empty);
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        ((android.widget.TextView) empty).setText(R.string.no_responses);
    }

    private void edit(final int idx) {
        final List<String> list = Prefs.quickResponses(this);
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setSingleLine(true);
        if (idx >= 0 && idx < list.size()) {
            et.setText(list.get(idx));
            et.setSelection(et.getText().length());
        }
        FrameLayout box = new FrameLayout(this);
        int p = Ui.dp(this, 22);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(idx < 0 ? R.string.add_response : R.string.edit_response)
                .setView(box)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String s = et.getText().toString().trim();
                        if (TextUtils.isEmpty(s)) return;
                        if (idx >= 0 && idx < list.size()) list.set(idx, s);
                        else list.add(s);
                        Prefs.setQuickResponses(QuickResponsesActivity.this, list);
                        load();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        Ui.showKeyboard(et);
    }
}
