package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog.Calls;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.Blocked;
import com.kushal.odialer.data.CallLogRepo;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.data.Marks;
import com.kushal.odialer.data.Messengers;
import com.kushal.odialer.data.Recordings;
import com.kushal.odialer.util.Avatar;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Sims;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.List;

/** Contact card / number details with call history and recordings. */
public class DetailsActivity extends BaseActivity {
    public static final String EXTRA_CONTACT_ID = "contact_id";
    public static final String EXTRA_NUMBER = "number";

    private long contactId = -1;
    private String number;
    private ContactsRepo.Detail detail;
    private List<CallLogRepo.Entry> history = new ArrayList<>();
    private List<Recordings.Rec> recs = new ArrayList<>();
    private boolean blocked;
    private List<Messengers.Action> apps = new ArrayList<>();
    private String waPkg;
    private String ringtoneUri;
    private String ringtoneTitle;
    private static final int REQ_RINGTONE = 301;
    private final MiniPlayer player = new MiniPlayer();

    public static void openContact(Context c, long id, String number) {
        Intent i = new Intent(c, DetailsActivity.class).putExtra(EXTRA_CONTACT_ID, id);
        if (number != null) i.putExtra(EXTRA_NUMBER, number);
        c.startActivity(i);
    }

    public static void openNumber(Context c, String number) {
        c.startActivity(new Intent(c, DetailsActivity.class).putExtra(EXTRA_NUMBER, number));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_details);
        setupToolbar(0);
        contactId = getIntent().getLongExtra(EXTRA_CONTACT_ID, -1);
        number = getIntent().getStringExtra(EXTRA_NUMBER);
        player.setListener(new MiniPlayer.Listener() {
            @Override
            public void onChanged(Uri playing, boolean isPlaying) { bindRecordings(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    protected void onPause() {
        super.onPause();
        player.stop();
    }

    private void load() {
        Bg.run(new Runnable() {
            @Override
            public void run() {
                long id = contactId;
                if (id < 0 && number != null) {
                    ContactsRepo.Info info = ContactsRepo.lookup(DetailsActivity.this, number);
                    if (info != null) id = info.contactId;
                }
                final ContactsRepo.Detail d = id >= 0 ? ContactsRepo.detail(DetailsActivity.this, id) : null;
                List<CallLogRepo.Entry> all = CallLogRepo.load(DetailsActivity.this, 3000);
                final List<CallLogRepo.Entry> h = new ArrayList<>();
                for (CallLogRepo.Entry e : all) if (matches(d, e.number)) h.add(e);
                List<Recordings.Rec> allRecs = Recordings.list(DetailsActivity.this, null);
                final List<Recordings.Rec> r = new ArrayList<>();
                for (Recordings.Rec rec : allRecs) if (!TextUtils.isEmpty(rec.number) && matches(d, rec.number)) r.add(rec);
                String primary = d != null && d.firstNumber() != null ? d.firstNumber() : number;
                final boolean bl = Blocked.isBlocked(DetailsActivity.this, primary);
                final long fid = id;
                final List<Messengers.Action> ap = d != null ? Messengers.forContact(DetailsActivity.this, id)
                        : new ArrayList<Messengers.Action>();
                final String wp = Messengers.whatsAppPackage(DetailsActivity.this);
                final String rt = d != null ? ContactsRepo.ringtone(DetailsActivity.this, id) : null;
                final String rtTitle = ringtoneTitle(rt);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (d == null && number == null) { finish(); return; }
                        contactId = d == null ? -1 : fid;
                        detail = d;
                        history = h;
                        recs = r;
                        blocked = bl;
                        apps = ap;
                        waPkg = wp;
                        ringtoneUri = rt;
                        ringtoneTitle = rtTitle;
                        bind();
                    }
                });
            }
        });
    }

    private boolean matches(ContactsRepo.Detail d, String n) {
        if (n == null) return false;
        if (d != null) {
            for (ContactsRepo.PhoneNum p : d.phones) if (Fmt.same(p.number, n)) return true;
            return false;
        }
        return Fmt.same(number, n);
    }

    private String primaryNumber() {
        if (detail != null) {
            if (number != null && ContactsRepo.phoneFor(detail, number) != null) return number;
            return detail.firstNumber();
        }
        return number;
    }

    private void bind() {
        final ImageView avatar = findViewById(R.id.avatar);
        TextView name = findViewById(R.id.name);
        TextView subtitle = findViewById(R.id.subtitle);
        final String pn = primaryNumber();
        String title = detail != null ? detail.name : Fmt.number(this, number);
        name.setText(title);
        Avatar.bind(avatar, detail != null ? detail.name : null, detail != null ? detail.photoUri : null,
                detail != null ? detail.name : number);
        if (detail != null && detail.photoFullUri != null) {
            final String full = detail.photoFullUri;
            Bg.run(new Runnable() {
                @Override
                public void run() {
                    final Bitmap bm = Avatar.load(DetailsActivity.this, full);
                    if (bm != null) Bg.main(new Runnable() {
                        @Override
                        public void run() { avatar.setImageBitmap(bm); }
                    });
                }
            });
        }
        String sub = null;
        if (detail != null && !TextUtils.isEmpty(detail.company)) {
            sub = detail.company + (TextUtils.isEmpty(detail.title) ? "" : " · " + detail.title);
        } else if (detail == null && Marks.get(this, number) != null) {
            sub = Marks.get(this, number);
            if (!history.isEmpty() && !TextUtils.isEmpty(history.get(0).location)) sub += " · " + history.get(0).location;
        } else if (!history.isEmpty() && !TextUtils.isEmpty(history.get(0).location)) {
            sub = history.get(0).location;
        }
        subtitle.setVisibility(sub == null ? View.GONE : View.VISIBLE);
        subtitle.setText(sub);

        // toolbar actions
        LinearLayout ta = findViewById(R.id.toolbar_actions);
        ta.removeAllViews();
        if (detail != null) {
            ImageButton star = toolbarButton(detail.starred ? R.drawable.ic_star : R.drawable.ic_star_border);
            if (detail.starred) Ui.tint(star, getColor(R.color.od_orange));
            star.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleStar(); }
            });
            ta.addView(star);
            ImageButton edit = toolbarButton(R.drawable.ic_edit);
            edit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(DetailsActivity.this, ContactEditActivity.class)
                            .putExtra(ContactEditActivity.EXTRA_CONTACT_ID, contactId));
                }
            });
            ta.addView(edit);
        }
        ImageButton more = toolbarButton(R.drawable.ic_more_vert);
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { moreMenu(v); }
        });
        ta.addView(more);

        // quick actions
        LinearLayout actions = findViewById(R.id.actions);
        actions.removeAllViews();
        if (pn != null) {
            actions.addView(Rows.action(this, R.drawable.ic_call, R.string.call, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.call(DetailsActivity.this, pn); }
            }));
            actions.addView(Rows.action(this, R.drawable.ic_message, R.string.message, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.sms(DetailsActivity.this, pn); }
            }));
            actions.addView(Rows.action(this, R.drawable.ic_videocam, R.string.video_call, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.call(DetailsActivity.this, pn, null, true); }
            }));
        }
        if (pn != null && (Messengers.hasWhatsApp(apps) || waPkg != null)) {
            View wa = Rows.action(this, R.drawable.ic_chat, R.string.whatsapp, new View.OnClickListener() {
                @Override
                public void onClick(View v) { MessengerSheet.show(DetailsActivity.this, contactId, pn); }
            });
            ((ImageView) wa.findViewById(R.id.action_icon)).setImageTintList(
                    android.content.res.ColorStateList.valueOf(getColor(R.color.od_whatsapp)));
            actions.addView(wa);
        }
        if (detail != null && !detail.emails.isEmpty()) {
            final String mail = detail.emails.get(0).address;
            actions.addView(Rows.action(this, R.drawable.ic_email, R.string.email, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.email(DetailsActivity.this, mail); }
            }));
        } else if (detail == null && pn != null) {
            actions.addView(Rows.action(this, R.drawable.ic_person_add, R.string.create_contact, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.newContact(DetailsActivity.this, pn); }
            }));
        }

        // numbers
        LinearLayout numbers = findViewById(R.id.numbers_card);
        numbers.removeAllViews();
        List<String[]> nums = new ArrayList<>();
        if (detail != null) {
            for (ContactsRepo.PhoneNum p : detail.phones) nums.add(new String[]{p.number, ContactsRepo.phoneLabel(this, p.type, p.label)});
        } else if (number != null) {
            String loc = !history.isEmpty() ? history.get(0).location : null;
            nums.add(new String[]{number, TextUtils.isEmpty(loc) ? getString(R.string.phone) : loc});
        }
        for (final String[] n : nums) {
            String label = n[1] + (blocked && Fmt.same(n[0], pn) ? "  ·  " + getString(R.string.type_blocked) : "");
            View row = Rows.row(this, 0, Fmt.number(this, n[0]), label, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.call(DetailsActivity.this, n[0]); }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) { numberMenu(v, n[0]); return true; }
            });
            Rows.endButton(row, R.drawable.ic_message, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.sms(DetailsActivity.this, n[0]); }
            });
            Rows.add(numbers, row);
        }
        numbers.setVisibility(nums.isEmpty() ? View.GONE : View.VISIBLE);

        bindApps(pn);

        // emails
        LinearLayout emails = findViewById(R.id.emails_card);
        emails.removeAllViews();
        if (detail != null) for (final ContactsRepo.EmailAddr e : detail.emails) {
            Rows.add(emails, Rows.row(this, R.drawable.ic_email, e.address, null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.email(DetailsActivity.this, e.address); }
            }));
        }
        emails.setVisibility(emails.getChildCount() > 0 ? View.VISIBLE : View.GONE);

        // options
        LinearLayout opts = findViewById(R.id.options_card);
        opts.removeAllViews();
        if (detail != null) {
            Rows.add(opts, Rows.row(this, detail.starred ? R.drawable.ic_star : R.drawable.ic_star_border,
                    getString(detail.starred ? R.string.remove_from_favorites : R.string.add_to_favorites), null, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) { toggleStar(); }
                    }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_share, getString(R.string.share_contact), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.shareContact(DetailsActivity.this, detail.lookupKey); }
            }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_bell, getString(R.string.ringtone), ringtoneTitle, new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickRingtone(); }
            }));
        } else if (number != null) {
            Rows.add(opts, Rows.row(this, R.drawable.ic_person_add, getString(R.string.create_contact), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.newContact(DetailsActivity.this, number); }
            }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_person, getString(R.string.add_to_contact), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Dial.addToExisting(DetailsActivity.this, number); }
            }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_info, getString(R.string.mark_number), Marks.get(this, number), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Marks.choose(DetailsActivity.this, number, new Runnable() {
                        @Override
                        public void run() { bind(); }
                    });
                }
            }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_copy, getString(R.string.copy_number), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Ui.copy(DetailsActivity.this, "number", number); }
            }));
            Rows.add(opts, Rows.row(this, R.drawable.ic_dialpad, getString(R.string.edit_number_before_call), null, new View.OnClickListener() {
                @Override
                public void onClick(View v) { editBeforeCall(number); }
            }));
        }
        if (pn != null) {
            View blockRow = Rows.row(this, R.drawable.ic_block, getString(blocked ? R.string.unblock_number : R.string.block_number), null,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) { toggleBlock(pn); }
                    });
            if (!blocked) {
                Rows.setTitleColor(blockRow, getColor(R.color.od_red));
                Rows.setIconTint(blockRow, getColor(R.color.od_red));
            }
            Rows.add(opts, blockRow);
        }

        bindRecordings();

        // history
        LinearLayout hist = findViewById(R.id.history_card);
        hist.removeAllViews();
        boolean multi = Sims.isMultiSim(this);
        int max = Math.min(history.size(), 60);
        for (int i = 0; i < max; i++) {
            CallLogRepo.Entry e = history.get(i);
            String what = getString(RecentsAdapter.typeText(e.type));
            if (e.duration > 0 && e.type != Calls.MISSED_TYPE) what += "  ·  " + Fmt.duration(e.duration);
            else if (e.type == Calls.OUTGOING_TYPE) what += "  ·  " + getString(R.string.not_connected);
            String when = Fmt.dateTime(this, e.date);
            int slot = multi ? Sims.index(this, e.accountId) : 0;
            if (slot > 0) when += "  ·  SIM " + slot;
            if (detail != null && detail.phones.size() > 1) when += "  ·  " + Fmt.number(this, e.number);
            View row = Rows.row(this, RecentsAdapter.typeIcon(e.type), what, when, null);
            Rows.setIconTint(row, RecentsAdapter.typeColor(this, e.type));
            if (e.type == Calls.MISSED_TYPE) Rows.setTitleColor(row, getColor(R.color.od_red));
            Rows.add(hist, row);
        }
        if (history.isEmpty()) Rows.add(hist, Rows.row(this, 0, getString(R.string.no_history), null, null));
    }

    private String ringtoneTitle(String uri) {
        if (TextUtils.isEmpty(uri)) return getString(R.string.ringtone_default);
        try {
            android.media.Ringtone r = android.media.RingtoneManager.getRingtone(this, Uri.parse(uri));
            if (r != null) return r.getTitle(this);
        } catch (Exception ignored) { }
        return getString(R.string.ringtone);
    }

    private void pickRingtone() {
        Intent i = new Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER);
        i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_RINGTONE);
        i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.ringtone));
        i.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                TextUtils.isEmpty(ringtoneUri) ? android.provider.Settings.System.DEFAULT_RINGTONE_URI : Uri.parse(ringtoneUri));
        try {
            startActivityForResult(i, REQ_RINGTONE);
        } catch (Exception e) {
            Ui.toast(this, R.string.perm_denied);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_RINGTONE || res != RESULT_OK || data == null || contactId < 0) return;
        Uri picked = data.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        final String value = picked == null || android.media.RingtoneManager.isDefault(picked) ? null : picked.toString();
        final long id = contactId;
        Bg.run(new Runnable() {
            @Override
            public void run() {
                ContactsRepo.setRingtone(DetailsActivity.this, id, value);
                Bg.main(new Runnable() {
                    @Override
                    public void run() { if (!isFinishing()) load(); }
                });
            }
        });
    }

    /** WhatsApp / Telegram / Signal … rows: Message, Voice call, Video call. */
    private void bindApps(final String pn) {
        LinearLayout card = findViewById(R.id.apps_card);
        card.removeAllViews();
        for (final Messengers.Action ac : apps) {
            View row = Rows.row(this, Messengers.iconFor(ac.kind), ac.label, ac.appName, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Messengers.launch(DetailsActivity.this, ac); }
            });
            Rows.setIconTint(row, ac.isWhatsApp() ? getColor(R.color.od_whatsapp) : ac.color != 0 ? ac.color : getColor(R.color.od_accent));
            Rows.add(card, row);
        }
        if (!Messengers.hasWhatsApp(apps) && waPkg != null && pn != null) {
            final boolean saved = detail != null;
            int green = getColor(R.color.od_whatsapp);
            String num = Fmt.number(this, pn);
            View msg = Rows.row(this, R.drawable.ic_message, getString(R.string.wa_message_on), num, new View.OnClickListener() {
                @Override
                public void onClick(View v) { Messengers.openWhatsAppChat(DetailsActivity.this, pn, waPkg); }
            });
            Rows.setIconTint(msg, green);
            Rows.add(card, msg);
            View.OnClickListener call = new View.OnClickListener() {
                @Override
                public void onClick(View v) { MessengerSheet.callFallback(DetailsActivity.this, pn, waPkg, saved); }
            };
            View voice = Rows.row(this, R.drawable.ic_call, getString(R.string.wa_voice_on), num, call);
            Rows.setIconTint(voice, green);
            Rows.add(card, voice);
            View video = Rows.row(this, R.drawable.ic_videocam, getString(R.string.wa_video_on), num, call);
            Rows.setIconTint(video, green);
            Rows.add(card, video);
        }
        card.setVisibility(card.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void bindRecordings() {
        LinearLayout card = findViewById(R.id.rec_card);
        card.removeAllViews();
        for (final Recordings.Rec r : recs) {
            boolean playing = r.uri.equals(player.current()) && player.isPlaying();
            View row = Rows.row(this, R.drawable.ic_wave, Fmt.dateTime(this, r.date), Fmt.clock(r.durationMs / 1000), null);
            Rows.setIconTint(row, getColor(R.color.od_accent));
            Rows.endButton(row, playing ? R.drawable.ic_pause : R.drawable.ic_play, new View.OnClickListener() {
                @Override
                public void onClick(View v) { player.toggle(DetailsActivity.this, r.uri); }
            });
            Rows.add(card, row);
        }
        int vis = recs.isEmpty() ? View.GONE : View.VISIBLE;
        card.setVisibility(vis);
        findViewById(R.id.rec_title).setVisibility(vis);
    }

    private ImageButton toolbarButton(int icon) {
        ImageButton b = new ImageButton(this);
        b.setImageResource(icon);
        b.setBackgroundResource(R.drawable.ripple_circle);
        Ui.tint(b, getColor(R.color.od_icon));
        b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
        return b;
    }

    private void toggleStar() {
        if (detail == null) return;
        final boolean s = !detail.starred;
        Bg.run(new Runnable() {
            @Override
            public void run() {
                ContactsRepo.setStarred(DetailsActivity.this, contactId, s);
                Bg.main(new Runnable() {
                    @Override
                    public void run() { load(); }
                });
            }
        });
    }

    private void toggleBlock(final String n) {
        if (!Perms.isDefaultDialer(this) || !Blocked.canBlock(this)) {
            Ui.toast(this, R.string.not_default_dialer);
            return;
        }
        if (blocked) {
            Blocked.unblock(this, n);
            Ui.toast(this, getString(R.string.unblocked_toast, Fmt.number(this, n)));
            load();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.block_number) + "?")
                .setMessage(Fmt.number(this, n))
                .setPositiveButton(R.string.block_number, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Blocked.block(DetailsActivity.this, n);
                        Ui.toast(DetailsActivity.this, getString(R.string.blocked_toast, Fmt.number(DetailsActivity.this, n)));
                        load();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void editBeforeCall(String n) {
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)).setClass(this, MainActivity.class));
    }

    private void numberMenu(View anchor, final String n) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add(0, 1, 0, R.string.copy_number);
        pm.getMenu().add(0, 2, 0, R.string.edit_number_before_call);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == 1) Ui.copy(DetailsActivity.this, "number", n);
                else editBeforeCall(n);
                return true;
            }
        });
        pm.show();
    }

    private void moreMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        if (!history.isEmpty()) m.add(0, 1, 0, R.string.delete_history);
        if (detail != null) m.add(0, 2, 0, R.string.delete_contact);
        else m.add(0, 3, 0, R.string.share);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                if (item.getItemId() == 1) {
                    new AlertDialog.Builder(DetailsActivity.this).setMessage(R.string.delete_selected_q)
                            .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    long[] ids = new long[history.size()];
                                    for (int i = 0; i < ids.length; i++) ids[i] = history.get(i).id;
                                    CallLogRepo.delete(DetailsActivity.this, ids);
                                    load();
                                }
                            }).setNegativeButton(R.string.cancel, null).show();
                } else if (item.getItemId() == 2) {
                    new AlertDialog.Builder(DetailsActivity.this).setMessage(R.string.delete_contact_q)
                            .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    ContactsRepo.delete(DetailsActivity.this, contactId);
                                    finish();
                                }
                            }).setNegativeButton(R.string.cancel, null).show();
                } else {
                    Dial.shareText(DetailsActivity.this, number);
                }
                return true;
            }
        });
        pm.show();
    }
}
