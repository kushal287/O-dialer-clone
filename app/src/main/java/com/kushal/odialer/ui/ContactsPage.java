package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Ui;
import com.kushal.odialer.widget.AlphabetIndex;

import java.util.ArrayList;
import java.util.List;

/** The Contacts tab. */
public class ContactsPage {
    private final MainActivity a;
    private final View root;
    private final ListView list;
    private final ContactsAdapter adapter;
    private final EditText search;
    private final AlphabetIndex index;
    private final TextView bubble;
    private final View empty, perm, clear;
    private List<ContactsRepo.Contact> all = new ArrayList<>();

    private final Runnable hideBubble = new Runnable() {
        @Override
        public void run() { bubble.setVisibility(View.GONE); }
    };

    ContactsPage(MainActivity act, View r) {
        a = act;
        root = r;
        list = r.findViewById(R.id.contacts_list);
        search = r.findViewById(R.id.contact_search);
        index = r.findViewById(R.id.alpha_index);
        bubble = r.findViewById(R.id.index_bubble);
        empty = r.findViewById(R.id.contacts_empty);
        perm = r.findViewById(R.id.contacts_perm);
        clear = r.findViewById(R.id.btn_search_clear);
        adapter = new ContactsAdapter(a);
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                ContactsRepo.Contact ct = adapter.getItem(pos);
                if (ct != null) DetailsActivity.openContact(a, ct.id, null);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                ContactsRepo.Contact ct = adapter.getItem(pos);
                if (ct != null) contactMenu(v, ct);
                return ct != null;
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override
            public void afterTextChanged(Editable s) { apply(); }
        });
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { search.setText(""); }
        });
        index.setListener(new AlphabetIndex.Listener() {
            @Override
            public void onLetter(String letter) {
                Bg.cancel(hideBubble);
                bubble.setText(letter);
                bubble.setVisibility(View.VISIBLE);
                int pos = adapter.positionFor(letter);
                if (pos >= 0) list.setSelectionFromTop(pos, 0);
            }

            @Override
            public void onRelease() { Bg.mainDelayed(hideBubble, 400); }
        });
        r.findViewById(R.id.btn_contact_add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { a.startActivity(new Intent(a, ContactEditActivity.class)); }
        });
        r.findViewById(R.id.btn_contacts_more).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PopupMenu pm = new PopupMenu(a, v);
                pm.getMenu().add(0, 1, 0, R.string.favorites);
                pm.getMenu().add(0, 2, 0, R.string.title_blocked);
                pm.getMenu().add(0, 3, 0, R.string.title_settings);
                pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
                    @Override
                    public boolean onMenuItemClick(MenuItem item) {
                        if (item.getItemId() == 1) { search.setText(""); list.setSelection(0); }
                        else if (item.getItemId() == 2) a.startActivity(new Intent(a, NumberListActivity.class)
                                .putExtra(NumberListActivity.EXTRA_MODE, NumberListActivity.MODE_BLOCKED));
                        else a.startActivity(new Intent(a, SettingsActivity.class));
                        return true;
                    }
                });
                pm.show();
            }
        });
        r.findViewById(R.id.btn_contacts_perm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { a.requestCore(); }
        });
    }

    void setVisible(boolean v) {
        root.setVisibility(v ? View.VISIBLE : View.GONE);
        if (!v) Ui.hideKeyboard(search);
    }

    void onResume() { reload(); }

    void reload() {
        if (!Perms.canReadContacts(a)) {
            perm.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
            index.setVisibility(View.GONE);
            empty.setVisibility(View.GONE);
            return;
        }
        perm.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<ContactsRepo.Contact> l = ContactsRepo.load(a);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        all = l;
                        apply();
                    }
                });
            }
        });
    }

    private void apply() {
        String q = search.getText().toString().trim();
        clear.setVisibility(q.length() > 0 ? View.VISIBLE : View.GONE);
        search.setHint(a.getString(R.string.search_contacts, all.size()));
        if (q.length() == 0) {
            adapter.setAll(all);
            index.setVisibility(all.size() > 12 ? View.VISIBLE : View.GONE);
            ((TextView) empty).setText(R.string.no_contacts);
        } else {
            adapter.setResults(all, q);
            index.setVisibility(View.GONE);
            ((TextView) empty).setText(R.string.no_results);
        }
        empty.setVisibility(adapter.contactCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private void contactMenu(View anchor, final ContactsRepo.Contact ct) {
        PopupMenu pm = new PopupMenu(a, anchor);
        Menu m = pm.getMenu();
        final String num = ct.firstNumber();
        if (num != null) {
            m.add(0, 1, 0, R.string.call);
            m.add(0, 2, 0, R.string.send_message);
        }
        m.add(0, 3, 0, ct.starred ? R.string.remove_from_favorites : R.string.add_to_favorites);
        m.add(0, 4, 0, R.string.edit);
        m.add(0, 5, 0, R.string.share_contact);
        m.add(0, 6, 0, R.string.delete_contact);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1: Dial.call(a, num); break;
                    case 2: Dial.sms(a, num); break;
                    case 3:
                        Bg.run(new Runnable() {
                            @Override
                            public void run() {
                                ContactsRepo.setStarred(a, ct.id, !ct.starred);
                                Bg.main(new Runnable() {
                                    @Override
                                    public void run() { reload(); }
                                });
                            }
                        });
                        break;
                    case 4:
                        a.startActivity(new Intent(a, ContactEditActivity.class).putExtra(ContactEditActivity.EXTRA_CONTACT_ID, ct.id));
                        break;
                    case 5: Dial.shareContact(a, ct.lookupKey); break;
                    case 6:
                        new AlertDialog.Builder(a)
                                .setMessage(R.string.delete_contact_q)
                                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int w) {
                                        ContactsRepo.delete(a, ct.id);
                                        reload();
                                    }
                                })
                                .setNegativeButton(R.string.cancel, null).show();
                        break;
                }
                return true;
            }
        });
        pm.show();
    }

    void focusSearch() {
        Ui.showKeyboard(search);
    }

    boolean onBack() {
        if (search.getText().length() > 0) { search.setText(""); return true; }
        return false;
    }
}
