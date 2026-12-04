package com.kushal.odialer.ui;

import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.view.View;

import com.kushal.odialer.R;
import com.kushal.odialer.data.CallLogRepo;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

/** Home screen: Phone (recents + dialpad) and Contacts tabs. */
public class MainActivity extends BaseActivity {
    public static final String EXTRA_ADD_CALL = "add_call";
    public static final String EXTRA_TAB = "tab";

    private PhonePage phone;
    private ContactsPage contacts;
    private View tabPhone, tabContacts;
    private int tab = 0;
    private boolean observing;

    private final Runnable reload = new Runnable() {
        @Override
        public void run() {
            ContactsRepo.invalidate();
            Avatar.clearCache();
            phone.reload();
            contacts.reload();
        }
    };

    private final ContentObserver observer = new ContentObserver(Bg.handler()) {
        @Override
        public void onChange(boolean selfChange) {
            Bg.cancel(reload);
            Bg.mainDelayed(reload, 500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        Ui.applyInsets(findViewById(R.id.root), findViewById(R.id.pages), findViewById(R.id.bottom_nav));
        phone = new PhonePage(this, findViewById(R.id.page_phone));
        contacts = new ContactsPage(this, findViewById(R.id.page_contacts));
        tabPhone = findViewById(R.id.tab_phone);
        tabContacts = findViewById(R.id.tab_contacts);
        tabPhone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { selectTab(0); }
        });
        tabContacts.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { selectTab(1); }
        });
        selectTab(b != null ? b.getInt(EXTRA_TAB, 0) : 0);
        handleIntent(getIntent());
        if (b == null) onboarding();
        com.kushal.odialer.util.CrashReport.showIfAny(this);
    }

    private void onboarding() {
        if (!Perms.isDefaultDialer(this) && !Prefs.bool(this, Prefs.ONBOARDED, false)) {
            Prefs.put(this, Prefs.ONBOARDED, true);
            Perms.requestDefaultDialer(this);
        } else {
            requestCore();
        }
    }

    /** Android blocks sideloaded apps from phone permissions until "Allow restricted settings" is turned on. */
    private void showRestrictedHelp() {
        try {
            new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.restricted_title)
                    .setMessage(R.string.restricted_msg)
                    .setPositiveButton(R.string.restricted_open, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", getPackageName(), null)));
                            } catch (Exception ignored) { }
                        }
                    })
                    .setNegativeButton(R.string.later, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int w) { requestCore(); }
                    })
                    .show();
        } catch (RuntimeException e) {
            requestCore();
        }
    }

    void requestCore() {
        String[] m = Perms.missing(this, Perms.core());
        if (m.length > 0) requestPermissions(m, Perms.REQ_CORE);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (contacts.onResult(req, res, data)) return;
        if (req == Perms.REQ_ROLE_DIALER) {
            phone.refreshBanner();
            if (!Perms.isDefaultDialer(this) && android.os.Build.VERSION.SDK_INT >= 33) showRestrictedHelp();
            else requestCore();
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        ContactsRepo.invalidate();
        phone.onResume();
        contacts.reload();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        String action = i.getAction();
        Uri data = i.getData();
        if (i.getBooleanExtra(EXTRA_ADD_CALL, false)) {
            selectTab(0);
            phone.setDigits("");
            phone.showDialpad(true);
            return;
        }
        if (data != null && "tel".equals(data.getScheme())
                && (Intent.ACTION_DIAL.equals(action) || Intent.ACTION_VIEW.equals(action) || "android.intent.action.CALL_BUTTON".equals(action))) {
            selectTab(0);
            phone.setDigits(data.getSchemeSpecificPart());
            phone.showDialpad(true);
        } else if (Intent.ACTION_DIAL.equals(action) || "android.intent.action.CALL_BUTTON".equals(action)) {
            selectTab(0);
            phone.showDialpad(true);
        } else if (Intent.ACTION_VIEW.equals(action) && CallLog.Calls.CONTENT_TYPE.equals(i.getType())) {
            selectTab(0);
            phone.showDialpad(false);
        }
        if (i.hasExtra(EXTRA_TAB)) selectTab(i.getIntExtra(EXTRA_TAB, 0));
    }

    void selectTab(int t) {
        tab = t;
        tabPhone.setSelected(t == 0);
        tabContacts.setSelected(t == 1);
        phone.setVisible(t == 0);
        contacts.setVisible(t == 1);
    }

    void openContactSearch() {
        selectTab(1);
        contacts.focusSearch();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(EXTRA_TAB, tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!observing) {
            try {
                getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer);
                getContentResolver().registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer);
                observing = true;
            } catch (Exception ignored) { }
        }
        phone.onResume();
        contacts.onResume();
        Bg.run(new Runnable() {
            @Override
            public void run() { CallLogRepo.markMissedSeen(MainActivity.this); }
        });
        if (Perms.isDefaultDialer(this)) {
            try {
                TelecomManager tm = (TelecomManager) getSystemService(TELECOM_SERVICE);
                tm.cancelMissedCallsNotification();
            } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        phone.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (observing) getContentResolver().unregisterContentObserver(observer);
        Bg.cancel(reload);
    }

    @Override
    public void onBackPressed() {
        if (tab == 0 && phone.onBack()) return;
        if (tab == 1 && contacts.onBack()) return;
        if (tab == 1) { selectTab(0); return; }
        super.onBackPressed();
    }
}
