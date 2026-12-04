package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.provider.Settings;
import android.telecom.PhoneAccountHandle;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.CallLogRepo;
import com.kushal.odialer.data.Messengers;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Sims;
import com.kushal.odialer.util.Ui;
import com.kushal.odialer.widget.Dialpad;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Phone tab: call history, dialpad and smart-dial search. */
public class PhonePage implements View.OnClickListener, Dialpad.Listener {
    private static final Pattern SECRET = Pattern.compile("^\\*#\\*#([0-9]+)#\\*#\\*$");

    private final MainActivity a;
    private final View root;
    private final ListView list, searchList;
    private final RecentsAdapter adapter;
    private final SearchAdapter search;
    private final View segAll, segMissed, banner, empty, perm, headerNormal, headerSelect, selBar, sheet, fab;
    private final View btnCall, btnSim1, btnSim2, btnBackspace;
    private final TextView digitsView, selCount, selAll, emptyText;
    private final Dialpad dialpad;

    private final StringBuilder digits = new StringBuilder();
    private boolean missedOnly, dialpadShown = true, selecting;
    private List<CallLogRepo.Entry> entries = new ArrayList<>();
    private Map<String, ContactsRepo.Contact> index;
    private List<ContactsRepo.Contact> contacts = new ArrayList<>();
    private int searchSeq;
    private ToneGenerator tone;

    PhonePage(MainActivity act, View r) {
        a = act;
        root = r;
        list = r.findViewById(R.id.recents_list);
        searchList = r.findViewById(R.id.search_list);
        segAll = r.findViewById(R.id.seg_all);
        segMissed = r.findViewById(R.id.seg_missed);
        banner = r.findViewById(R.id.default_banner);
        empty = r.findViewById(R.id.recents_empty);
        emptyText = (TextView) empty;
        perm = r.findViewById(R.id.recents_perm);
        headerNormal = r.findViewById(R.id.header_normal);
        headerSelect = r.findViewById(R.id.header_select);
        selBar = r.findViewById(R.id.sel_bar);
        sheet = r.findViewById(R.id.dialpad_sheet);
        fab = r.findViewById(R.id.fab_dialpad);
        btnCall = r.findViewById(R.id.btn_call);
        btnSim1 = r.findViewById(R.id.btn_call_sim1);
        btnSim2 = r.findViewById(R.id.btn_call_sim2);
        btnBackspace = r.findViewById(R.id.btn_backspace);
        digitsView = r.findViewById(R.id.digits);
        selCount = r.findViewById(R.id.sel_count);
        selAll = r.findViewById(R.id.btn_sel_all);
        dialpad = r.findViewById(R.id.dialpad);

        adapter = new RecentsAdapter(a);
        list.setAdapter(adapter);
        search = new SearchAdapter(a);
        searchList.setAdapter(search);

        int[] clicks = {R.id.seg_all, R.id.seg_missed, R.id.btn_set_default, R.id.btn_recents_perm, R.id.btn_phone_more,
                R.id.btn_phone_search, R.id.btn_sel_close, R.id.btn_sel_all, R.id.btn_sel_delete, R.id.fab_dialpad,
                R.id.btn_dialpad_hide, R.id.btn_call, R.id.btn_call_sim1, R.id.btn_call_sim2, R.id.btn_backspace};
        for (int id : clicks) r.findViewById(id).setOnClickListener(this);
        segAll.setSelected(true);

        btnBackspace.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) { setDigits(""); return true; }
        });
        digitsView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) { digitsMenu(); return true; }
        });
        dialpad.setListener(this);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                if (selecting) { adapter.toggle(pos); updateSelection(); return; }
                CallLogRepo.Entry e = adapter.getItem(pos).first();
                if (TextUtils.isEmpty(e.number)) return;
                PhoneAccountHandle h = Sims.isMultiSim(a) ? Sims.byId(a, e.accountId) : null;
                if (Sims.preferred(a) != null) h = null;
                Dial.call(a, e.number, h, false);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                if (!selecting) startSelection();
                adapter.toggle(pos);
                updateSelection();
                return true;
            }
        });
        adapter.setInfoListener(new RecentsAdapter.InfoListener() {
            @Override
            public void onInfo(CallLogRepo.Group g) {
                CallLogRepo.Entry e = g.first();
                if (g.contact != null) DetailsActivity.openContact(a, g.contact.id, e.number);
                else if (!TextUtils.isEmpty(e.number)) DetailsActivity.openNumber(a, e.number);
            }
        });
        AbsListView.OnScrollListener collapse = new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL && dialpadShown && (view == searchList || digits.length() == 0)) showDialpad(false);
            }

            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) { }
        };
        list.setOnScrollListener(collapse);
        searchList.setOnScrollListener(collapse);
        searchList.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                SearchAdapter.Row row = search.getItem(pos);
                String typed = digits.toString();
                switch (row.action) {
                    case SearchAdapter.ACTION_CREATE: Dial.newContact(a, typed); break;
                    case SearchAdapter.ACTION_ADD: Dial.addToExisting(a, typed); break;
                    case SearchAdapter.ACTION_SMS: Dial.sms(a, typed); break;
                    default:
                        Dial.call(a, row.number);
                        clearSoon();
                }
            }
        });
        searchList.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                SearchAdapter.Row row = search.getItem(pos);
                if (row.action != 0) return false;
                if (row.contactId >= 0) DetailsActivity.openContact(a, row.contactId, row.number);
                else DetailsActivity.openNumber(a, row.number);
                return true;
            }
        });
        updateDigits();
    }

    void setVisible(boolean v) { root.setVisibility(v ? View.VISIBLE : View.GONE); }

    void onResume() {
        refreshBanner();
        updateCallButtons();
        dialpad.setHaptics(Prefs.keyVibrate(a));
        reload();
    }

    void onPause() {
        if (tone != null) { tone.release(); tone = null; }
    }

    void refreshBanner() {
        banner.setVisibility(Perms.isDefaultDialer(a) || selecting ? View.GONE : View.VISIBLE);
    }

    void reload() {
        if (!Perms.canReadLog(a)) {
            perm.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
            list.setVisibility(View.GONE);
            return;
        }
        perm.setVisibility(View.GONE);
        list.setVisibility(View.VISIBLE);
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<CallLogRepo.Entry> e = CallLogRepo.load(a, 2000);
                final Map<String, ContactsRepo.Contact> idx = ContactsRepo.index(a);
                final List<ContactsRepo.Contact> cts = ContactsRepo.load(a);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        entries = e;
                        index = idx;
                        contacts = cts;
                        applyGroups();
                        if (digits.length() > 0) runSearch();
                    }
                });
            }
        });
    }

    private void applyGroups() {
        List<CallLogRepo.Group> groups = CallLogRepo.group(entries, index, Prefs.groupRecents(a), missedOnly);
        adapter.set(groups);
        emptyText.setText(missedOnly ? R.string.no_missed : R.string.no_recents);
        empty.setVisibility(groups.isEmpty() ? View.VISIBLE : View.GONE);
        if (selecting) updateSelection();
    }

    private void setMissed(boolean m) {
        missedOnly = m;
        segAll.setSelected(!m);
        segMissed.setSelected(m);
        segAll.setElevation(m ? 0 : Ui.dp(a, 1));
        segMissed.setElevation(m ? Ui.dp(a, 1) : 0);
        applyGroups();
        list.setSelection(0);
    }

    // ---------------- Selection mode ----------------

    private void startSelection() {
        selecting = true;
        adapter.setSelecting(true);
        headerNormal.setVisibility(View.GONE);
        headerSelect.setVisibility(View.VISIBLE);
        selBar.setVisibility(View.VISIBLE);
        banner.setVisibility(View.GONE);
        sheet.setVisibility(View.GONE);
        fab.setVisibility(View.GONE);
        updateSelection();
    }

    private void exitSelection() {
        selecting = false;
        adapter.setSelecting(false);
        headerNormal.setVisibility(View.VISIBLE);
        headerSelect.setVisibility(View.GONE);
        selBar.setVisibility(View.GONE);
        sheet.setVisibility(View.VISIBLE);
        dialpadShown = true;
        showDialpad(false);
        refreshBanner();
    }

    private void updateSelection() {
        int n = adapter.selectedCount();
        selCount.setText(a.getString(R.string.n_selected, n));
        boolean all = n > 0 && n == adapter.getCount();
        selAll.setText(all ? R.string.deselect_all : R.string.select_all);
        selBar.setAlpha(n > 0 ? 1f : 0.4f);
        selBar.findViewById(R.id.btn_sel_delete).setEnabled(n > 0);
    }

    private void deleteSelected() {
        final long[] ids = adapter.selectedIds();
        if (ids.length == 0) return;
        new AlertDialog.Builder(a)
                .setMessage(R.string.delete_selected_q)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Bg.run(new Runnable() {
                            @Override
                            public void run() {
                                CallLogRepo.delete(a, ids);
                                Bg.main(new Runnable() {
                                    @Override
                                    public void run() { exitSelection(); reload(); }
                                });
                            }
                        });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    boolean onBack() {
        if (selecting) { exitSelection(); return true; }
        if (digits.length() > 0) { setDigits(""); return true; }
        return false;
    }

    // ---------------- Dialpad ----------------

    void showDialpad(final boolean show) {
        if (selecting) return;
        if (show == dialpadShown && sheet.getVisibility() == View.VISIBLE) return;
        dialpadShown = show;
        sheet.setVisibility(View.VISIBLE);
        sheet.animate().cancel();
        fab.animate().cancel();
        if (show) {
            sheet.setTranslationY(sheet.getHeight() > 0 ? sheet.getHeight() : Ui.dp(a, 420));
            sheet.animate().translationY(0).setDuration(220).setInterpolator(new DecelerateInterpolator()).withEndAction(null).start();
            fab.animate().scaleX(0).scaleY(0).setDuration(120).withEndAction(new Runnable() {
                @Override
                public void run() { fab.setVisibility(View.GONE); }
            }).start();
        } else {
            sheet.animate().translationY(sheet.getHeight()).setDuration(200).setInterpolator(new DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() { if (!dialpadShown) sheet.setVisibility(View.INVISIBLE); }
                    }).start();
            fab.setVisibility(View.VISIBLE);
            fab.setScaleX(0);
            fab.setScaleY(0);
            fab.animate().scaleX(1).scaleY(1).setDuration(180).withEndAction(null).start();
        }
    }

    void setDigits(String s) {
        digits.setLength(0);
        if (s != null) digits.append(Fmt.dialable(s));
        updateDigits();
    }

    private void clearSoon() {
        Bg.mainDelayed(new Runnable() {
            @Override
            public void run() { setDigits(""); }
        }, 600);
    }

    private void updateDigits() {
        String raw = digits.toString();
        String shown = Fmt.number(a, raw);
        digitsView.setText(shown);
        float size = raw.length() <= 11 ? 34 : raw.length() <= 14 ? 30 : raw.length() <= 18 ? 26 : 22;
        digitsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        btnBackspace.setVisibility(raw.length() > 0 ? View.VISIBLE : View.INVISIBLE);
        boolean searching = raw.length() > 0;
        searchList.setVisibility(searching ? View.VISIBLE : View.GONE);
        if (searching) runSearch();
        else search.set(new ArrayList<SearchAdapter.Row>());
        checkSpecial(raw);
    }

    private void runSearch() {
        final String q = digits.toString();
        final int seq = ++searchSeq;
        final List<ContactsRepo.Contact> cts = contacts;
        final List<CallLogRepo.Entry> rec = entries;
        final boolean t9 = Prefs.t9(a);
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<SearchAdapter.Row> rows = SearchAdapter.search(a, q, cts, rec, t9);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (seq == searchSeq) {
                            search.set(rows);
                            searchList.setSelection(0);
                        }
                    }
                });
            }
        });
    }

    private void checkSpecial(String s) {
        if ("*#06#".equals(s)) {
            showImei();
            setDigits("");
            return;
        }
        Matcher m = SECRET.matcher(s);
        if (m.matches()) {
            String code = m.group(1);
            boolean sent = false;
            try {
                TelephonyManager tm = (TelephonyManager) a.getSystemService(Context.TELEPHONY_SERVICE);
                tm.sendDialerSpecialCode(code);
                sent = true;
            } catch (Exception ignored) { }
            if (!sent) Ui.toast(a, R.string.not_default_dialer);
            setDigits("");
        }
    }

    private void showImei() {
        StringBuilder sb = new StringBuilder();
        try {
            TelephonyManager tm = (TelephonyManager) a.getSystemService(Context.TELEPHONY_SERVICE);
            @SuppressWarnings("deprecation")
            int n = Math.max(1, android.os.Build.VERSION.SDK_INT >= 30 ? tm.getActiveModemCount() : tm.getPhoneCount());
            for (int i = 0; i < n; i++) {
                String imei = tm.getImei(i);
                if (!TextUtils.isEmpty(imei)) sb.append("IMEI").append(n > 1 ? " " + (i + 1) : "").append(": ").append(imei).append('\n');
            }
        } catch (Throwable ignored) { }
        if (sb.length() == 0) sb.append(a.getString(R.string.imei_unavailable));
        new AlertDialog.Builder(a).setTitle(R.string.imei).setMessage(sb.toString().trim()).setPositiveButton(R.string.ok, null).show();
    }

    private void updateCallButtons() {
        boolean dual = Sims.accounts(a).size() > 1 && Sims.preferred(a) == null;
        btnCall.setVisibility(dual ? View.GONE : View.VISIBLE);
        btnSim1.setVisibility(dual ? View.VISIBLE : View.GONE);
        btnSim2.setVisibility(dual ? View.VISIBLE : View.GONE);
    }

    private void placeCall(PhoneAccountHandle h) {
        if (digits.length() == 0) {
            String last = CallLogRepo.lastOutgoing(a);
            if (!TextUtils.isEmpty(last)) setDigits(last);
            return;
        }
        Dial.call(a, digits.toString(), h, false);
        clearSoon();
    }

    private void playTone(char key) {
        if (!Prefs.tones(a)) return;
        AudioManager am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        int mode = am == null ? AudioManager.RINGER_MODE_NORMAL : am.getRingerMode();
        if (mode != AudioManager.RINGER_MODE_NORMAL) return;
        try {
            if (Settings.System.getInt(a.getContentResolver(), Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 0) return;
        } catch (Exception ignored) { }
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_DTMF, 70);
            tone.startTone(toneFor(key), 150);
        } catch (Exception ignored) { }
    }

    static int toneFor(char key) {
        switch (key) {
            case '1': return ToneGenerator.TONE_DTMF_1;
            case '2': return ToneGenerator.TONE_DTMF_2;
            case '3': return ToneGenerator.TONE_DTMF_3;
            case '4': return ToneGenerator.TONE_DTMF_4;
            case '5': return ToneGenerator.TONE_DTMF_5;
            case '6': return ToneGenerator.TONE_DTMF_6;
            case '7': return ToneGenerator.TONE_DTMF_7;
            case '8': return ToneGenerator.TONE_DTMF_8;
            case '9': return ToneGenerator.TONE_DTMF_9;
            case '*': return ToneGenerator.TONE_DTMF_S;
            case '#': return ToneGenerator.TONE_DTMF_P;
            default: return ToneGenerator.TONE_DTMF_0;
        }
    }

    @Override
    public void onKeyDown(char key) {
        digits.append(key);
        playTone(key);
        updateDigits();
    }

    @Override
    public void onKeyUp(char key) { }

    @Override
    public boolean onKeyLong(char key) {
        int len = digits.length();
        if (len == 0) return false;
        char last = digits.charAt(len - 1);
        switch (key) {
            case '0':
                if (last == '0') { digits.setCharAt(len - 1, '+'); updateDigits(); return true; }
                return false;
            case '*':
                if (last == '*') { digits.setCharAt(len - 1, ','); updateDigits(); return true; }
                return false;
            case '#':
                if (last == '#') { digits.setCharAt(len - 1, ';'); updateDigits(); return true; }
                return false;
            case '1':
                if (len == 1) { setDigits(""); Dial.voicemail(a); return true; }
                return false;
            default:
                if (len == 1 && key >= '2' && key <= '9') { speedDial(key - '0'); return true; }
                return false;
        }
    }

    private void speedDial(final int key) {
        setDigits("");
        String num = Prefs.speedDial(a, key);
        if (!TextUtils.isEmpty(num)) { Dial.call(a, num); return; }
        new AlertDialog.Builder(a)
                .setTitle(R.string.title_speed_dial)
                .setMessage(a.getString(R.string.speed_dial_not_set, String.valueOf(key)))
                .setPositiveButton(R.string.set, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) { a.startActivity(new Intent(a, SpeedDialActivity.class)); }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void digitsMenu() {
        PopupMenu pm = new PopupMenu(a, digitsView);
        Menu m = pm.getMenu();
        if (digits.length() > 0) m.add(0, 2, 0, R.string.copy);
        m.add(0, 1, 0, R.string.paste);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == 1) {
                    String p = Ui.paste(a);
                    if (p != null) setDigits(digits + p);
                } else Ui.copy(a, "number", digits.toString());
                return true;
            }
        });
        pm.show();
    }

    private void moreMenu(View anchor) {
        PopupMenu pm = new PopupMenu(a, anchor);
        Menu m = pm.getMenu();
        if (digits.length() > 0) {
            m.add(0, 10, 0, R.string.add_pause);
            m.add(0, 11, 0, R.string.add_wait);
            m.add(0, 12, 0, R.string.send_message);
            if (Messengers.whatsAppPackage(a) != null) m.add(0, 13, 0, R.string.whatsapp);
        }
        if (adapter.getCount() > 0) {
            m.add(0, 1, 1, R.string.edit);
            m.add(0, 2, 1, R.string.clear_call_log);
        }
        m.add(0, 3, 2, R.string.title_recordings);
        m.add(0, 4, 2, R.string.title_blocked);
        m.add(0, 5, 2, R.string.title_speed_dial);
        m.add(0, 6, 2, R.string.title_settings);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 10: digits.append(','); updateDigits(); break;
                    case 11: digits.append(';'); updateDigits(); break;
                    case 12: Dial.sms(a, digits.toString()); break;
                    case 13: MessengerSheet.show(a, -1, digits.toString()); break;
                    case 1: startSelection(); break;
                    case 2: confirmClearAll(); break;
                    case 3: a.startActivity(new Intent(a, RecordingsActivity.class)); break;
                    case 4: a.startActivity(new Intent(a, NumberListActivity.class).putExtra(NumberListActivity.EXTRA_MODE, NumberListActivity.MODE_BLOCKED)); break;
                    case 5: a.startActivity(new Intent(a, SpeedDialActivity.class)); break;
                    case 6: a.startActivity(new Intent(a, SettingsActivity.class)); break;
                }
                return true;
            }
        });
        pm.show();
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(a)
                .setTitle(R.string.clear_call_log)
                .setMessage(R.string.clear_call_log_q)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Bg.run(new Runnable() {
                            @Override
                            public void run() {
                                CallLogRepo.deleteAll(a);
                                Bg.main(new Runnable() {
                                    @Override
                                    public void run() { reload(); }
                                });
                            }
                        });
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == R.id.seg_all) setMissed(false);
        else if (id == R.id.seg_missed) setMissed(true);
        else if (id == R.id.btn_set_default) Perms.requestDefaultDialer(a);
        else if (id == R.id.btn_recents_perm) a.requestCore();
        else if (id == R.id.btn_phone_more) moreMenu(v);
        else if (id == R.id.btn_phone_search) a.openContactSearch();
        else if (id == R.id.btn_sel_close) exitSelection();
        else if (id == R.id.btn_sel_all) {
            adapter.selectAll(adapter.selectedCount() != adapter.getCount());
            updateSelection();
        } else if (id == R.id.btn_sel_delete) deleteSelected();
        else if (id == R.id.fab_dialpad) showDialpad(true);
        else if (id == R.id.btn_dialpad_hide) showDialpad(false);
        else if (id == R.id.btn_call) placeCall(null);
        else if (id == R.id.btn_call_sim1 || id == R.id.btn_call_sim2) {
            List<PhoneAccountHandle> acc = Sims.accounts(a);
            int i = id == R.id.btn_call_sim1 ? 0 : 1;
            placeCall(acc.size() > i ? acc.get(i) : null);
        } else if (id == R.id.btn_backspace) {
            if (digits.length() > 0) {
                digits.setLength(digits.length() - 1);
                updateDigits();
            }
        }
    }
}
