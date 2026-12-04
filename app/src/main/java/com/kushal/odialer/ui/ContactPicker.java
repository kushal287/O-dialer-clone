package com.kushal.odialer.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Ui;

import java.util.List;

/** In-app contact chooser dialog. */
public final class ContactPicker {
    public interface Callback { void onPicked(long contactId, String name, String number); }

    private ContactPicker() {}

    public static void pick(final Activity a, final Callback cb) {
        final LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final EditText search = new EditText(a);
        search.setHint(R.string.search);
        search.setSingleLine(true);
        search.setBackgroundResource(R.drawable.bg_input);
        int p = Ui.dp(a, 12);
        search.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), Ui.dp(a, 8));
        box.addView(search, lp);
        final ListView list = new ListView(a);
        list.setDivider(null);
        final ContactsAdapter adapter = new ContactsAdapter(a);
        list.setAdapter(adapter);
        box.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(a, 420)));
        final AlertDialog d = new AlertDialog.Builder(a).setTitle(R.string.add_to_contact).setView(box)
                .setNegativeButton(R.string.cancel, null).create();
        final List<ContactsRepo.Contact>[] holder = new List[1];
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<ContactsRepo.Contact> l = ContactsRepo.load(a);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        holder[0] = l;
                        adapter.setResults(l, "");
                    }
                });
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override
            public void afterTextChanged(Editable s) {
                if (holder[0] != null) adapter.setResults(holder[0], s.toString());
            }
        });
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                ContactsRepo.Contact ct = adapter.getItem(pos);
                if (ct == null) return;
                d.dismiss();
                cb.onPicked(ct.id, ct.name, ct.firstNumber());
            }
        });
        d.show();
    }
}
