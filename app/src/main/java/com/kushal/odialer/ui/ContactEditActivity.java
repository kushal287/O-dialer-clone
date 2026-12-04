package com.kushal.odialer.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Ui;

/** Create or edit a contact. */
public class ContactEditActivity extends BaseActivity {
    public static final String EXTRA_CONTACT_ID = "contact_id";
    public static final String EXTRA_NUMBER = "number";

    private static final int[] TYPES = {Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK, Phone.TYPE_MAIN, Phone.TYPE_OTHER};

    private long contactId = -1;
    private long rawId = -1;
    private EditText name, company;
    private LinearLayout phones, emails;
    private ImageView avatar;
    private boolean dirty;

    private final TextWatcher watcher = new TextWatcher() {
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
        @Override
        public void afterTextChanged(Editable s) {
            dirty = true;
            String n = name.getText().toString();
            Avatar.bind(avatar, n, null, n);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_edit);
        contactId = getIntent().getLongExtra(EXTRA_CONTACT_ID, -1);
        setupToolbar(contactId >= 0 ? R.string.title_edit_contact : R.string.title_new_contact);
        ((ImageButton) findViewById(R.id.btn_back)).setImageResource(R.drawable.ic_close);
        ImageButton save = new ImageButton(this);
        save.setImageResource(R.drawable.ic_check);
        save.setBackgroundResource(R.drawable.ripple_circle);
        Ui.tint(save, getColor(R.color.od_accent));
        save.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        save.setContentDescription(getString(R.string.save));
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { save(); }
        });
        ((LinearLayout) findViewById(R.id.toolbar_actions)).addView(save);

        name = findViewById(R.id.edit_name);
        company = findViewById(R.id.edit_company);
        phones = findViewById(R.id.phones);
        emails = findViewById(R.id.emails);
        avatar = findViewById(R.id.avatar);
        Avatar.bind(avatar, null, null, null);
        findViewById(R.id.btn_add_phone).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { addPhone("", Phone.TYPE_MOBILE).requestFocus(); }
        });
        findViewById(R.id.btn_add_email).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { addEmail("").requestFocus(); }
        });

        final String extraNumber = getIntent().getStringExtra(EXTRA_NUMBER);
        if (contactId >= 0) {
            Bg.run(new Runnable() {
                @Override
                public void run() {
                    final ContactsRepo.Detail d = ContactsRepo.detail(ContactEditActivity.this, contactId);
                    Bg.main(new Runnable() {
                        @Override
                        public void run() { fill(d, extraNumber); }
                    });
                }
            });
        } else {
            addPhone(extraNumber == null ? "" : extraNumber, Phone.TYPE_MOBILE);
            name.addTextChangedListener(watcher);
            Ui.showKeyboard(name);
        }
    }

    private void fill(ContactsRepo.Detail d, String extraNumber) {
        if (d == null) { finish(); return; }
        rawId = d.rawContactId;
        name.setText(d.name);
        company.setText(d.company);
        Avatar.bind(avatar, d.name, d.photoUri, d.name);
        for (ContactsRepo.PhoneNum p : d.phones) addPhone(p.number, p.type);
        for (ContactsRepo.EmailAddr e : d.emails) addEmail(e.address);
        if (!TextUtils.isEmpty(extraNumber) && ContactsRepo.phoneFor(d, extraNumber) == null) {
            addPhone(extraNumber, Phone.TYPE_MOBILE);
            dirty = true;
        }
        if (d.phones.isEmpty() && TextUtils.isEmpty(extraNumber)) addPhone("", Phone.TYPE_MOBILE);
        name.addTextChangedListener(watcher);
    }

    private EditText addPhone(String number, int type) {
        final View row = LayoutInflater.from(this).inflate(R.layout.edit_field_row, phones, false);
        final EditText value = row.findViewById(R.id.field_value);
        final TextView typeView = row.findViewById(R.id.field_type);
        value.setInputType(InputType.TYPE_CLASS_PHONE);
        value.setHint(R.string.enter_number);
        value.setText(number);
        value.addTextChangedListener(watcher);
        setType(typeView, type);
        typeView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PopupMenu pm = new PopupMenu(ContactEditActivity.this, v);
                for (int i = 0; i < TYPES.length; i++) pm.getMenu().add(0, TYPES[i], i, ContactsRepo.phoneLabel(ContactEditActivity.this, TYPES[i], null));
                pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
                    @Override
                    public boolean onMenuItemClick(MenuItem item) {
                        setType(typeView, item.getItemId());
                        dirty = true;
                        return true;
                    }
                });
                pm.show();
            }
        });
        row.findViewById(R.id.field_remove).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { phones.removeView(row); dirty = true; }
        });
        phones.addView(row);
        return value;
    }

    private void setType(TextView v, int type) {
        v.setTag(type);
        v.setText(ContactsRepo.phoneLabel(this, type, null));
    }

    private EditText addEmail(String address) {
        final View row = LayoutInflater.from(this).inflate(R.layout.edit_field_row, emails, false);
        EditText value = row.findViewById(R.id.field_value);
        value.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        value.setHint(R.string.email);
        value.setText(address);
        value.addTextChangedListener(watcher);
        row.findViewById(R.id.field_type).setVisibility(View.GONE);
        row.findViewById(R.id.field_remove).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { emails.removeView(row); dirty = true; }
        });
        emails.addView(row);
        return value;
    }

    private void save() {
        if (!Perms.ensure(this, Perms.REQ_CORE, Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS)) return;
        final ContactsRepo.Edit e = new ContactsRepo.Edit();
        e.name = name.getText().toString().trim();
        e.company = company.getText().toString().trim();
        for (int i = 0; i < phones.getChildCount(); i++) {
            View row = phones.getChildAt(i);
            String n = ((EditText) row.findViewById(R.id.field_value)).getText().toString().trim();
            Object t = row.findViewById(R.id.field_type).getTag();
            if (n.length() > 0) e.phones.add(new String[]{n, String.valueOf(t == null ? Phone.TYPE_MOBILE : (Integer) t)});
        }
        for (int i = 0; i < emails.getChildCount(); i++) {
            String m = ((EditText) emails.getChildAt(i).findViewById(R.id.field_value)).getText().toString().trim();
            if (m.length() > 0) e.emails.add(m);
        }
        if (e.name.length() == 0 && e.phones.isEmpty()) {
            Ui.toast(this, R.string.name_or_number_required);
            return;
        }
        Ui.hideKeyboard(name);
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final boolean ok;
                if (rawId >= 0) ok = ContactsRepo.update(ContactEditActivity.this, rawId, e);
                else ok = ContactsRepo.create(ContactEditActivity.this, e) >= 0;
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        Ui.toast(ContactEditActivity.this, ok ? R.string.saved : R.string.perm_denied);
                        if (ok) finish();
                    }
                });
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (!dirty) { super.onBackPressed(); return; }
        new AlertDialog.Builder(this)
                .setMessage(R.string.discard_changes_q)
                .setPositiveButton(R.string.discard, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
