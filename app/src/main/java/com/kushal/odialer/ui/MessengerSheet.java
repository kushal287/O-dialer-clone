package com.kushal.odialer.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.data.Messengers;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.List;

/** Chooser with WhatsApp (and other messenger) Message / Voice call / Video call for a number or contact. */
public final class MessengerSheet {
    private MessengerSheet() {}

    private static final class Item {
        int icon;
        int color;
        String text;
        Runnable run;
    }

    /** contactId may be -1; then the number is looked up in contacts. */
    public static void show(final Activity a, final long contactId, final String number) {
        Bg.run(new Runnable() {
            @Override
            public void run() {
                long id = contactId;
                if (id < 0 && !TextUtils.isEmpty(number) && Perms.canReadContacts(a)) {
                    ContactsRepo.Info info = ContactsRepo.lookup(a, number);
                    if (info != null) id = info.contactId;
                }
                final List<Messengers.Action> acts = id >= 0 ? Messengers.forContact(a, id) : new ArrayList<Messengers.Action>();
                final String wa = Messengers.whatsAppPackage(a);
                final boolean saved = id >= 0;
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (a.isFinishing()) return;
                        present(a, acts, wa, number, saved);
                    }
                });
            }
        });
    }

    private static void present(final Activity a, List<Messengers.Action> acts, final String wa, final String number, final boolean saved) {
        final List<Item> items = new ArrayList<>();
        boolean hasWa = Messengers.hasWhatsApp(acts);
        for (final Messengers.Action ac : acts) {
            Item it = new Item();
            it.icon = Messengers.iconFor(ac.kind);
            it.color = ac.color != 0 ? ac.color : a.getColor(R.color.od_accent);
            it.text = ac.isWhatsApp() ? ac.label : ac.label + "  ·  " + ac.appName;
            it.run = new Runnable() {
                @Override
                public void run() { Messengers.launch(a, ac); }
            };
            items.add(it);
        }
        if (!hasWa && wa != null && !TextUtils.isEmpty(number)) {
            final int green = a.getColor(R.color.od_whatsapp);
            Item msg = new Item();
            msg.icon = R.drawable.ic_message;
            msg.color = green;
            msg.text = a.getString(R.string.wa_message_on);
            msg.run = new Runnable() {
                @Override
                public void run() { Messengers.openWhatsAppChat(a, number, wa); }
            };
            items.add(0, msg);
            Item voice = new Item();
            voice.icon = R.drawable.ic_call;
            voice.color = green;
            voice.text = a.getString(R.string.wa_voice_on);
            voice.run = new Runnable() {
                @Override
                public void run() { callFallback(a, number, wa, saved); }
            };
            items.add(1, voice);
            Item video = new Item();
            video.icon = R.drawable.ic_videocam;
            video.color = green;
            video.text = a.getString(R.string.wa_video_on);
            video.run = voice.run;
            items.add(2, video);
        }
        if (items.isEmpty()) {
            Ui.toast(a, R.string.wa_not_installed);
            return;
        }
        String title = hasWa || (acts.isEmpty() && wa != null) ? a.getString(R.string.whatsapp)
                : acts.size() > 0 ? acts.get(0).appName : a.getString(R.string.messengers);
        if (acts.isEmpty() && !TextUtils.isEmpty(number)) title += "  ·  " + Fmt.number(a, number);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setAdapter(new BaseAdapter() {
                    @Override public int getCount() { return items.size(); }
                    @Override public Object getItem(int p) { return items.get(p); }
                    @Override public long getItemId(int p) { return p; }
                    @Override
                    public View getView(int p, View v, ViewGroup parent) {
                        if (v == null) v = a.getLayoutInflater().inflate(R.layout.item_action, parent, false);
                        Item it = items.get(p);
                        ImageView icon = v.findViewById(R.id.icon);
                        icon.setImageResource(it.icon);
                        Ui.tint(icon, it.color);
                        TextView t = v.findViewById(R.id.text);
                        t.setText(it.text);
                        t.setTextColor(a.getColor(R.color.od_text));
                        return v;
                    }
                }, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) { items.get(which).run.run(); }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** WhatsApp offers no public intent to call a number it hasn't synced; open the chat instead. */
    static void callFallback(final Activity a, final String number, final String wa, boolean saved) {
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(R.string.whatsapp)
                .setMessage(saved ? R.string.wa_call_sync_q : R.string.wa_call_save_q)
                .setPositiveButton(R.string.wa_open_chat, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (Messengers.openWhatsAppChat(a, number, wa)) Ui.toast(a, R.string.wa_tap_call);
                    }
                })
                .setNegativeButton(R.string.cancel, null);
        if (!saved) b.setNeutralButton(R.string.wa_save_contact, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int w) { Dial.newContact(a, number); }
        });
        b.show();
    }
}
