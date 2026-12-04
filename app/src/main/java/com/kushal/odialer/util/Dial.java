package com.kushal.odialer.util;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.telephony.TelephonyManager;
import android.text.TextUtils;
import android.widget.CheckBox;
import android.widget.LinearLayout;

import com.kushal.odialer.R;
import com.kushal.odialer.ui.ContactEditActivity;
import com.kushal.odialer.ui.ContactPicker;

import java.util.List;

/** User facing actions: calling, messaging, adding contacts. */
public final class Dial {
    private Dial() {}

    public static void call(Activity a, String number) { call(a, number, null, false); }

    public static void call(final Activity a, final String number, PhoneAccountHandle handle, final boolean video) {
        if (TextUtils.isEmpty(number)) { Ui.toast(a, R.string.no_number); return; }
        if (!Perms.ensure(a, Perms.REQ_CORE, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)) return;
        if (handle == null) {
            final List<PhoneAccountHandle> accts = Sims.accounts(a);
            if (accts.size() > 1) {
                PhoneAccountHandle pref = Sims.preferred(a);
                if (pref != null) handle = pref;
                else {
                    chooseSim(a, accts, new SimChosen() {
                        @Override
                        public void onChosen(PhoneAccountHandle h) { place(a, number, h, video); }
                    });
                    return;
                }
            }
        }
        place(a, number, handle, video);
    }

    public interface SimChosen { void onChosen(PhoneAccountHandle h); }

    public static void chooseSim(final Activity a, final List<PhoneAccountHandle> accts, final SimChosen cb) {
        String[] labels = new String[accts.size()];
        for (int i = 0; i < accts.size(); i++) {
            labels[i] = a.getString(R.string.sim_n, i + 1) + "  ·  " + Sims.label(a, accts.get(i));
        }
        final CheckBox remember = new CheckBox(a);
        remember.setText(R.string.remember_choice);
        LinearLayout box = new LinearLayout(a);
        int p = Ui.dp(a, 20);
        box.setPadding(p, 0, p, 0);
        box.addView(remember);
        new AlertDialog.Builder(a)
                .setTitle(R.string.choose_sim)
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        PhoneAccountHandle h = accts.get(which);
                        if (remember.isChecked()) Prefs.put(a, Prefs.DEFAULT_SIM, h.getId());
                        cb.onChosen(h);
                    }
                })
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public static void place(Context c, String number, PhoneAccountHandle handle, boolean video) {
        Uri uri = Uri.fromParts("tel", number, null);
        Bundle extras = new Bundle();
        if (handle != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle);
        if (video) extras.putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL);
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            tm.placeCall(uri, extras);
        } catch (SecurityException e) {
            try {
                Intent i = new Intent(Intent.ACTION_CALL, uri);
                if (handle != null) i.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Exception e2) {
                Ui.toast(c, R.string.perm_denied);
            }
        }
    }

    public static void voicemail(Activity a) {
        String vm = null;
        try {
            TelephonyManager tm = (TelephonyManager) a.getSystemService(Context.TELEPHONY_SERVICE);
            vm = tm == null ? null : tm.getVoiceMailNumber();
        } catch (SecurityException ignored) { }
        if (TextUtils.isEmpty(vm)) {
            try {
                Intent i = new Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL);
                a.startActivity(i);
            } catch (Exception e) {
                Ui.toast(a, R.string.voicemail_not_set);
            }
            return;
        }
        if (!Perms.ensure(a, Perms.REQ_CORE, Manifest.permission.CALL_PHONE)) return;
        try {
            TelecomManager tm = (TelecomManager) a.getSystemService(Context.TELECOM_SERVICE);
            tm.placeCall(Uri.fromParts("voicemail", "", null), new Bundle());
        } catch (Exception e) {
            place(a, vm, null, false);
        }
    }

    public static void sms(Context c, String number) {
        try {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number == null ? "" : number, null));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (ActivityNotFoundException e) {
            Ui.toast(c, "No messaging app");
        }
    }

    public static void email(Context c, String address) {
        try {
            c.startActivity(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)));
        } catch (ActivityNotFoundException e) {
            Ui.toast(c, "No email app");
        }
    }

    public static void newContact(Context c, String number) {
        Intent i = new Intent(c, ContactEditActivity.class);
        if (number != null) i.putExtra(ContactEditActivity.EXTRA_NUMBER, number);
        c.startActivity(i);
    }

    public static void addToExisting(final Activity a, final String number) {
        ContactPicker.pick(a, new ContactPicker.Callback() {
            @Override
            public void onPicked(long contactId, String name, String pickedNumber) {
                Intent i = new Intent(a, ContactEditActivity.class);
                i.putExtra(ContactEditActivity.EXTRA_CONTACT_ID, contactId);
                i.putExtra(ContactEditActivity.EXTRA_NUMBER, number);
                a.startActivity(i);
            }
        });
    }

    public static void shareText(Context c, String text) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, text);
        c.startActivity(Intent.createChooser(i, c.getString(R.string.share)));
    }

    public static void shareContact(Context c, String lookupKey) {
        if (lookupKey == null) return;
        Uri uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey);
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE);
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startActivity(Intent.createChooser(i, c.getString(R.string.share_contact)));
    }

    public static void openCarrierSettings(Context c) {
        try {
            Intent i = new Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS);
            c.startActivity(i);
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
            } catch (Exception ignored) { }
        }
    }
}
