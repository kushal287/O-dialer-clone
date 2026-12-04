package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

/** Assign contacts/numbers to dialpad keys 2–9 (key 1 is voicemail). */
public class SpeedDialActivity extends BaseActivity {
    private LinearLayout container;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scroll);
        setupToolbar(R.string.title_speed_dial);
        container = findViewById(R.id.container);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        final Context app = getApplicationContext();
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final String[] nums = new String[10];
                final String[] names = new String[10];
                boolean canLookup = Perms.canReadContacts(app);
                for (int k = 2; k <= 9; k++) {
                    nums[k] = Prefs.speedDial(app, k);
                    if (nums[k] != null && canLookup) {
                        ContactsRepo.Info info = ContactsRepo.lookup(app, nums[k]);
                        if (info != null) names[k] = info.name;
                    }
                }
                Bg.main(new Runnable() {
                    @Override
                    public void run() { if (!isDestroyed()) show(nums, names); }
                });
            }
        });
    }

    private TextView keyBadge(String key) {
        TextView t = new TextView(this);
        t.setText(key);
        t.setTextSize(17);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(getColor(R.color.od_accent));
        t.setBackgroundResource(R.drawable.bg_accent_soft_circle);
        return t;
    }

    private View keyRow(String key, String title, String summary, View.OnClickListener l) {
        View row = Rows.row(this, 0, title, summary, l);
        LinearLayout ll = (LinearLayout) row;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
        lp.setMarginEnd(Ui.dp(this, 14));
        ll.addView(keyBadge(key), 0, lp);
        return row;
    }

    private void show(String[] nums, String[] names) {
        container.removeAllViews();
        View sp = new View(this);
        container.addView(sp, new LinearLayout.LayoutParams(1, Ui.dp(this, 12)));
        LinearLayout card = Rows.card(this);
        Rows.add(card, keyRow("1", getString(R.string.voicemail), getString(R.string.voicemail_key), new View.OnClickListener() {
            @Override
            public void onClick(View v) { Dial.voicemail(SpeedDialActivity.this); }
        }));
        for (int k = 2; k <= 9; k++) {
            final int key = k;
            String title, sum;
            if (nums[k] == null) {
                title = getString(R.string.not_set);
                sum = null;
            } else if (!TextUtils.isEmpty(names[k])) {
                title = names[k];
                sum = Fmt.number(this, nums[k]);
            } else {
                title = Fmt.number(this, nums[k]);
                sum = null;
            }
            View row = keyRow(String.valueOf(k), title, sum, new View.OnClickListener() {
                @Override
                public void onClick(View v) { edit(key); }
            });
            if (nums[k] == null) Rows.setTitleColor(row, getColor(R.color.od_text3));
            Rows.add(card, row);
        }
        container.addView(card);
    }

    private void edit(final int key) {
        boolean set = Prefs.speedDial(this, key) != null;
        String[] items = set
                ? new String[]{getString(R.string.from_contacts), getString(R.string.enter_number), getString(R.string.clear)}
                : new String[]{getString(R.string.from_contacts), getString(R.string.enter_number)};
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.key_n, String.valueOf(key)))
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            ContactPicker.pick(SpeedDialActivity.this, new ContactPicker.Callback() {
                                @Override
                                public void onPicked(long contactId, String name, String number) { assign(key, number); }
                            });
                        } else if (which == 1) {
                            enterNumber(key);
                        } else {
                            Prefs.setSpeedDial(SpeedDialActivity.this, key, null);
                            load();
                        }
                    }
                })
                .show();
    }

    private void assign(int key, String number) {
        if (TextUtils.isEmpty(Fmt.dialable(number))) { Ui.toast(this, R.string.no_number); return; }
        Prefs.setSpeedDial(this, key, number.trim());
        load();
    }

    private void enterNumber(final int key) {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_PHONE);
        et.setHint(R.string.enter_number);
        et.setSingleLine(true);
        String cur = Prefs.speedDial(this, key);
        if (cur != null) et.setText(cur);
        FrameLayout box = new FrameLayout(this);
        int p = Ui.dp(this, 22);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.key_n, String.valueOf(key)))
                .setView(box)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) { assign(key, et.getText().toString()); }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        Ui.showKeyboard(et);
    }
}
