package com.kushal.odialer.ui;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.telecom.PhoneAccountHandle;
import android.telephony.TelephonyManager;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Sims;
import com.kushal.odialer.util.Ui;

import java.util.List;

/** All dialer settings, grouped in rounded cards. */
public class SettingsActivity extends BaseActivity {
    private LinearLayout container;

    private static final String[] AUTO_KEYS = {"off", "all", "unknown", "specified"};
    private static final int[] AUTO_LABELS = {R.string.s_auto_record_off, R.string.s_auto_record_all,
            R.string.s_auto_record_unknown, R.string.s_auto_record_specified};
    private static final String[] SRC_KEYS = {"auto", "voice_call", "voice_comm", "mic"};
    private static final int[] SRC_LABELS = {R.string.s_source_auto, R.string.s_source_voice_call,
            R.string.s_source_voice_comm, R.string.s_source_mic};
    private static final String[] THEME_KEYS = {"system", "light", "dark"};
    private static final int[] THEME_LABELS = {R.string.s_theme_system, R.string.s_theme_light, R.string.s_theme_dark};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scroll);
        setupToolbar(R.string.title_settings);
        container = findViewById(R.id.container);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        build();
    }

    private void build() {
        container.removeAllViews();

        // Default app
        LinearLayout top = Rows.card(this);
        final boolean isDefault = Perms.isDefaultDialer(this);
        View def = Rows.chevronRow(this, getString(R.string.s_default_app),
                getString(isDefault ? R.string.s_is_default : R.string.s_not_default), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (!isDefault) Perms.requestDefaultDialer(SettingsActivity.this);
                        else openSystemDefaultApps();
                    }
                });
        Rows.add(top, def);
        container.addView(spacer());
        container.addView(top);

        // Call recording
        container.addView(Rows.section(this, getString(R.string.s_call_recording)));
        LinearLayout rec = Rows.card(this);
        final String auto = Prefs.autoRecord(this);
        Rows.add(rec, Rows.chevronRow(this, getString(R.string.s_auto_record), getString(AUTO_LABELS[indexOf(AUTO_KEYS, auto)]),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        choose(R.string.s_auto_record, AUTO_KEYS, AUTO_LABELS, auto, new Chosen() {
                            @Override
                            public void on(String key) {
                                Prefs.put(SettingsActivity.this, Prefs.AUTO_RECORD, key);
                                if (!"off".equals(key)) Perms.ensure(SettingsActivity.this, Perms.REQ_MIC, android.Manifest.permission.RECORD_AUDIO);
                                if ("specified".equals(key) && Prefs.autoRecordNumbers(SettingsActivity.this).isEmpty())
                                    openNumbers(NumberListActivity.MODE_AUTO_RECORD);
                                build();
                            }
                        });
                    }
                }));
        if ("specified".equals(auto)) {
            int n = Prefs.autoRecordNumbers(this).size();
            Rows.add(rec, Rows.chevronRow(this, getString(R.string.s_specified_numbers),
                    n == 0 ? getString(R.string.no_numbers) : getResources().getQuantityString(R.plurals.n_numbers, n, n),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) { openNumbers(NumberListActivity.MODE_AUTO_RECORD); }
                    }));
        }
        final String src = Prefs.recordSource(this);
        Rows.add(rec, Rows.chevronRow(this, getString(R.string.s_record_source), getString(SRC_LABELS[indexOf(SRC_KEYS, src)]),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        choose(R.string.s_record_source, SRC_KEYS, SRC_LABELS, src, new Chosen() {
                            @Override
                            public void on(String key) { Prefs.put(SettingsActivity.this, Prefs.RECORD_SOURCE, key); build(); }
                        });
                    }
                }));
        Rows.add(rec, sw(R.string.s_record_speaker, R.string.s_record_speaker_sum, Prefs.RECORD_SPEAKER, Prefs.recordSpeaker(this)));
        Rows.add(rec, Rows.chevronRow(this, getString(R.string.s_view_recordings), null, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, RecordingsActivity.class)); }
        }));
        container.addView(rec);

        // Calls
        container.addView(Rows.section(this, getString(R.string.s_calls)));
        LinearLayout calls = Rows.card(this);
        final List<PhoneAccountHandle> accts = Sims.accounts(this);
        if (accts.size() > 1) {
            String cur = Prefs.defaultSim(this);
            String sum = getString(R.string.s_ask_every_time);
            for (int i = 0; i < accts.size(); i++) {
                if (accts.get(i).getId().equals(cur)) sum = getString(R.string.sim_n, i + 1) + "  ·  " + Sims.label(this, accts.get(i));
            }
            Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_default_sim), sum, new View.OnClickListener() {
                @Override
                public void onClick(View v) { chooseDefaultSim(accts); }
            }));
        }
        Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_speed_dial), null, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, SpeedDialActivity.class)); }
        }));
        Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_quick_responses), getString(R.string.s_quick_responses_sum),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) { startActivity(new Intent(SettingsActivity.this, QuickResponsesActivity.class)); }
                }));
        Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_ringtone), getString(R.string.s_ringtone_sum), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS));
                } catch (Exception e) {
                    try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
                }
            }
        }));
        Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_voicemail), null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL));
                } catch (Exception e) {
                    Dial.openCarrierSettings(SettingsActivity.this);
                }
            }
        }));
        Rows.add(calls, Rows.chevronRow(this, getString(R.string.s_carrier_settings), getString(R.string.s_carrier_settings_sum),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) { Dial.openCarrierSettings(SettingsActivity.this); }
                }));
        container.addView(calls);

        // Blocking
        container.addView(Rows.section(this, getString(R.string.s_blocked)));
        LinearLayout block = Rows.card(this);
        Rows.add(block, Rows.chevronRow(this, getString(R.string.s_blocked), null, new View.OnClickListener() {
            @Override
            public void onClick(View v) { openNumbers(NumberListActivity.MODE_BLOCKED); }
        }));
        Rows.add(block, blockSwitch(R.string.s_block_unknown, Prefs.BLOCK_UNKNOWN, Prefs.blockUnknown(this)));
        Rows.add(block, blockSwitch(R.string.s_block_private, Prefs.BLOCK_PRIVATE, Prefs.blockPrivate(this)));
        if (!isDefault) {
            final boolean held = Perms.isScreeningHeld(this);
            Rows.add(block, Rows.chevronRow(this, getString(R.string.s_call_screening),
                    held ? getString(R.string.enabled) : getString(R.string.s_call_screening_sum), new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (!held) Perms.requestScreening(SettingsActivity.this);
                            else openSystemDefaultApps();
                        }
                    }));
        }
        container.addView(block);

        // During calls
        container.addView(Rows.section(this, getString(R.string.s_incall)));
        LinearLayout in = Rows.card(this);
        Rows.add(in, sw(R.string.s_vibrate_connect, 0, Prefs.VIBRATE_CONNECT, Prefs.vibrateConnect(this)));
        Rows.add(in, sw(R.string.s_vibrate_end, 0, Prefs.VIBRATE_END, Prefs.vibrateEnd(this)));
        Rows.add(in, sw(R.string.s_flip_silence, 0, Prefs.FLIP_SILENCE, Prefs.flipSilence(this)));
        Rows.add(in, sw(R.string.s_proximity, 0, Prefs.PROXIMITY, Prefs.proximity(this)));
        Rows.add(in, sw(R.string.s_volume_silence, 0, Prefs.VOLUME_SILENCE, Prefs.volumeSilence(this)));
        container.addView(in);

        // Dialpad
        container.addView(Rows.section(this, getString(R.string.s_dialpad)));
        LinearLayout pad = Rows.card(this);
        Rows.add(pad, sw(R.string.s_dialpad_tones, 0, Prefs.DIALPAD_TONES, Prefs.tones(this)));
        Rows.add(pad, sw(R.string.s_dialpad_vibrate, 0, Prefs.DIALPAD_VIBRATE, Prefs.keyVibrate(this)));
        Rows.add(pad, sw(R.string.s_t9, 0, Prefs.T9, Prefs.t9(this)));
        container.addView(pad);

        // Display
        container.addView(Rows.section(this, getString(R.string.s_display)));
        LinearLayout disp = Rows.card(this);
        final String theme = Prefs.theme(this);
        Rows.add(disp, Rows.chevronRow(this, getString(R.string.s_theme), getString(THEME_LABELS[indexOf(THEME_KEYS, theme)]),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        choose(R.string.s_theme, THEME_KEYS, THEME_LABELS, theme, new Chosen() {
                            @Override
                            public void on(String key) {
                                if (key.equals(Prefs.theme(SettingsActivity.this))) return;
                                Prefs.put(SettingsActivity.this, Prefs.THEME, key);
                                recreate();
                            }
                        });
                    }
                }));
        Rows.add(disp, sw(R.string.s_group_recents, 0, Prefs.GROUP_RECENTS, Prefs.groupRecents(this)));
        Rows.add(disp, sw(R.string.s_show_photos, 0, Prefs.SHOW_PHOTOS, Prefs.showPhotos(this)));
        final boolean sortLast = Prefs.sortLast(this);
        Rows.add(disp, Rows.chevronRow(this, getString(R.string.s_sort_by),
                getString(sortLast ? R.string.s_sort_last : R.string.s_sort_first), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        choose(R.string.s_sort_by, new String[]{"first", "last"}, new int[]{R.string.s_sort_first, R.string.s_sort_last},
                                sortLast ? "last" : "first", new Chosen() {
                                    @Override
                                    public void on(String key) {
                                        Prefs.put(SettingsActivity.this, Prefs.SORT_LAST, "last".equals(key));
                                        ContactsRepo.invalidate();
                                        build();
                                    }
                                });
                    }
                }));
        final boolean lastFirst = Prefs.nameLastFirst(this);
        Rows.add(disp, Rows.chevronRow(this, getString(R.string.s_name_format),
                getString(lastFirst ? R.string.s_last_first : R.string.s_first_last), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        choose(R.string.s_name_format, new String[]{"first", "last"}, new int[]{R.string.s_first_last, R.string.s_last_first},
                                lastFirst ? "last" : "first", new Chosen() {
                                    @Override
                                    public void on(String key) {
                                        Prefs.put(SettingsActivity.this, Prefs.NAME_LAST_FIRST, "last".equals(key));
                                        ContactsRepo.invalidate();
                                        build();
                                    }
                                });
                    }
                }));
        container.addView(disp);

        // About
        container.addView(Rows.section(this, getString(R.string.s_about)));
        LinearLayout about = Rows.card(this);
        String version = "1.1.0";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = pi.versionName;
        } catch (Exception ignored) { }
        Rows.add(about, Rows.row(this, 0, getString(R.string.app_name), getString(R.string.s_version) + " " + version, null));
        container.addView(about);
    }

    private View spacer() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.dp(this, 8)));
        return v;
    }

    private View sw(int title, int summary, final String key, boolean value) {
        return Rows.switchRow(this, getString(title), summary == 0 ? null : getString(summary), value,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean on) {
                        Prefs.put(SettingsActivity.this, key, on);
                        if (Prefs.SHOW_PHOTOS.equals(key) || Prefs.GROUP_RECENTS.equals(key)) ContactsRepo.invalidate();
                    }
                });
    }

    private View blockSwitch(int title, final String key, boolean value) {
        return Rows.switchRow(this, getString(title), getString(R.string.s_block_sum), value,
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean on) {
                        Prefs.put(SettingsActivity.this, key, on);
                        if (on && !Perms.isDefaultDialer(SettingsActivity.this) && !Perms.isScreeningHeld(SettingsActivity.this)) {
                            Perms.requestScreening(SettingsActivity.this);
                        }
                    }
                });
    }

    private void openNumbers(int mode) {
        startActivity(new Intent(this, NumberListActivity.class).putExtra(NumberListActivity.EXTRA_MODE, mode));
    }

    private void openSystemDefaultApps() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Exception e) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); } catch (Exception ignored) { }
        }
    }

    private void chooseDefaultSim(final List<PhoneAccountHandle> accts) {
        final String[] keys = new String[accts.size() + 1];
        final String[] labels = new String[accts.size() + 1];
        keys[0] = "";
        labels[0] = getString(R.string.s_ask_every_time);
        int sel = 0;
        String cur = Prefs.defaultSim(this);
        for (int i = 0; i < accts.size(); i++) {
            keys[i + 1] = accts.get(i).getId();
            labels[i + 1] = getString(R.string.sim_n, i + 1) + "  ·  " + Sims.label(this, accts.get(i));
            if (keys[i + 1].equals(cur)) sel = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.s_default_sim)
                .setSingleChoiceItems(labels, sel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Prefs.put(SettingsActivity.this, Prefs.DEFAULT_SIM, keys[which]);
                        d.dismiss();
                        build();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private interface Chosen { void on(String key); }

    private void choose(int title, final String[] keys, int[] labels, String current, final Chosen cb) {
        String[] texts = new String[labels.length];
        for (int i = 0; i < labels.length; i++) texts[i] = getString(labels[i]);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(texts, indexOf(keys, current), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        d.dismiss();
                        cb.on(keys[which]);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static int indexOf(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return 0;
    }
}
