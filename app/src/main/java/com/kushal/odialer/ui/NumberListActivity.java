package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.Blocked;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Manages a list of phone numbers: blocked numbers or numbers to auto-record. */
public class NumberListActivity extends BaseActivity {
    public static final String EXTRA_MODE = "mode";
    public static final int MODE_BLOCKED = 0;
    public static final int MODE_AUTO_RECORD = 1;

    private int mode;
    private LinearLayout container;
    private TextView empty;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scroll);
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_BLOCKED);
        setupToolbar(mode == MODE_BLOCKED ? R.string.title_blocked : R.string.title_auto_record_numbers);
        container = findViewById(R.id.container);
        empty = findViewById(R.id.empty);
        View fab = findViewById(R.id.fab);
        fab.setVisibility(View.VISIBLE);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { addDialog(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        load();
    }

    private boolean blockingAvailable() {
        return Perms.isDefaultDialer(this) && Blocked.canBlock(this);
    }

    private void load() {
        if (mode == MODE_BLOCKED && !blockingAvailable()) {
            container.removeAllViews();
            findViewById(R.id.fab).setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            empty.setText(R.string.blocking_needs_default);
            empty.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { Perms.requestDefaultDialer(NumberListActivity.this); }
            });
            return;
        }
        findViewById(R.id.fab).setVisibility(View.VISIBLE);
        empty.setOnClickListener(null);
        empty.setClickable(false);
        final Context app = getApplicationContext();
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<String> nums;
                if (mode == MODE_BLOCKED) nums = Blocked.list(app);
                else {
                    nums = new ArrayList<>(Prefs.autoRecordNumbers(app));
                    Collections.sort(nums);
                }
                final List<String> names = new ArrayList<>();
                boolean canLookup = Perms.canReadContacts(app);
                for (String n : nums) {
                    ContactsRepo.Info info = canLookup ? ContactsRepo.lookup(app, n) : null;
                    names.add(info == null ? null : info.name);
                }
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (!isDestroyed()) show(nums, names);
                    }
                });
            }
        });
    }

    private void show(List<String> nums, List<String> names) {
        container.removeAllViews();
        empty.setVisibility(nums.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(mode == MODE_BLOCKED ? R.string.no_blocked : R.string.no_numbers);
        if (nums.isEmpty()) return;
        View sp = new View(this);
        container.addView(sp, new LinearLayout.LayoutParams(1, Ui.dp(this, 12)));
        LinearLayout card = Rows.card(this);
        for (int i = 0; i < nums.size(); i++) {
            final String n = nums.get(i);
            String name = names.get(i);
            String pretty = Fmt.number(this, n);
            View row = Rows.row(this, mode == MODE_BLOCKED ? R.drawable.ic_block : R.drawable.ic_record,
                    TextUtils.isEmpty(name) ? pretty : name, TextUtils.isEmpty(name) ? null : pretty, null);
            if (mode == MODE_BLOCKED) Rows.setIconTint(row, getColor(R.color.od_red));
            ImageButton rm = Rows.endButton(row, R.drawable.ic_close, new View.OnClickListener() {
                @Override
                public void onClick(View v) { remove(n); }
            });
            Ui.tint(rm, getColor(R.color.od_text2));
            rm.setContentDescription(getString(R.string.remove));
            Rows.add(card, row);
        }
        container.addView(card);
    }

    private void remove(final String n) {
        if (mode == MODE_BLOCKED) {
            Blocked.unblock(this, n);
            Ui.toast(this, getString(R.string.unblocked_toast, Fmt.number(this, n)));
        } else {
            Set<String> s = Prefs.autoRecordNumbers(this);
            s.remove(n);
            Prefs.setAutoRecordNumbers(this, s);
        }
        load();
    }

    private void add(String raw) {
        String n = raw == null ? "" : raw.trim();
        if (TextUtils.isEmpty(Fmt.dialable(n))) {
            Ui.toast(this, R.string.no_number);
            return;
        }
        if (mode == MODE_BLOCKED) {
            if (Blocked.block(this, n)) Ui.toast(this, getString(R.string.blocked_toast, Fmt.number(this, n)));
            else Ui.toast(this, R.string.perm_denied);
        } else {
            Set<String> s = Prefs.autoRecordNumbers(this);
            for (String e : s) if (Fmt.same(e, n)) { load(); return; }
            s.add(Fmt.dialable(n));
            Prefs.setAutoRecordNumbers(this, s);
        }
        load();
    }

    private void addDialog() {
        String[] items = {getString(R.string.enter_number), getString(R.string.from_contacts)};
        new AlertDialog.Builder(this)
                .setTitle(R.string.add_number)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) enterNumber();
                        else ContactPicker.pick(NumberListActivity.this, new ContactPicker.Callback() {
                            @Override
                            public void onPicked(long contactId, String name, String number) { add(number); }
                        });
                    }
                })
                .show();
    }

    private void enterNumber() {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_PHONE);
        et.setHint(R.string.enter_number);
        et.setSingleLine(true);
        FrameLayout box = new FrameLayout(this);
        int p = Ui.dp(this, 22);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(et);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(R.string.add_number)
                .setView(box)
                .setPositiveButton(R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) { add(et.getText().toString()); }
                })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.show();
        Ui.showKeyboard(et);
    }
}
