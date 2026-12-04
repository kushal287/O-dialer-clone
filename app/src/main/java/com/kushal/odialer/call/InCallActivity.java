package com.kushal.odialer.call;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.PhoneAccountHandle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.ui.MainActivity;
import com.kushal.odialer.util.Avatar;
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

/** Full screen incoming / ongoing call UI. */
public class InCallActivity extends Activity implements CallManager.Listener, View.OnClickListener {
    public static final String ACTION_ANSWER = "com.kushal.odialer.ANSWER";
    private static final String EXTRA_DIALPAD = "show_dialpad";

    private TextView name, number, status, simLabel, heldText, dtmfDigits;
    private ImageView avatar, bgPhoto;
    private View bgScrim, controls, incoming, waiting, heldBar, keypad, recDot;
    private View btnRecord, btnHold, btnAdd, btnMute, btnKeypad, btnSpeaker;
    private String boundPhoto = "";
    private PowerManager.WakeLock proximity;
    private boolean ending;
    private final StringBuilder dtmf = new StringBuilder();

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateStatus();
            Bg.mainDelayed(this, 500);
        }
    };

    public static Intent intent(Context c, boolean dialpad) {
        return new Intent(c, InCallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                .putExtra(EXTRA_DIALPAD, dialpad);
    }

    public static void start(Context c, boolean dialpad) {
        try {
            c.startActivity(intent(c, dialpad));
        } catch (Exception ignored) { }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        Ui.edgeToEdge(this, false);
        setContentView(R.layout.activity_incall);
        name = findViewById(R.id.call_name);
        number = findViewById(R.id.call_number);
        status = findViewById(R.id.call_status);
        simLabel = findViewById(R.id.sim_label);
        heldText = findViewById(R.id.held_text);
        dtmfDigits = findViewById(R.id.dtmf_digits);
        avatar = findViewById(R.id.call_avatar);
        bgPhoto = findViewById(R.id.bg_photo);
        bgScrim = findViewById(R.id.bg_scrim);
        controls = findViewById(R.id.controls);
        incoming = findViewById(R.id.incoming);
        waiting = findViewById(R.id.waiting_actions);
        heldBar = findViewById(R.id.held_bar);
        keypad = findViewById(R.id.keypad_panel);
        recDot = findViewById(R.id.rec_dot);
        View content = findViewById(R.id.content);
        Ui.applyInsets(findViewById(R.id.root), content, content);
        final View kb = findViewById(R.id.keypad_bottom);
        final int kb0 = kb.getPaddingBottom();
        keypad.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets in) {
                kb.setPadding(0, 0, 0, kb0 + in.getSystemWindowInsetBottom());
                return in;
            }
        });

        btnRecord = control(R.id.btn_record, R.drawable.ic_record, R.string.record);
        btnHold = control(R.id.btn_hold, R.drawable.ic_pause, R.string.hold);
        btnAdd = control(R.id.btn_add, R.drawable.ic_add_call, R.string.add_call);
        btnMute = control(R.id.btn_mute, R.drawable.ic_mic_off, R.string.mute);
        btnKeypad = control(R.id.btn_keypad, R.drawable.ic_dialpad, R.string.keypad);
        btnSpeaker = control(R.id.btn_speaker, R.drawable.ic_speaker, R.string.speaker);
        int[] ids = {R.id.btn_end, R.id.btn_answer, R.id.btn_decline, R.id.btn_reply, R.id.btn_remind, R.id.btn_swap,
                R.id.btn_end_keypad, R.id.btn_hide_keypad, R.id.btn_end_answer, R.id.btn_hold_answer, R.id.call_name};
        for (int id : ids) findViewById(id).setOnClickListener(this);

        Dialpad pad = findViewById(R.id.dtmf_pad);
        pad.setDark(true, 66);
        pad.setListener(new Dialpad.Listener() {
            @Override
            public void onKeyDown(char key) {
                Call c = CallManager.primary();
                if (c != null) c.playDtmfTone(key);
                dtmf.append(key);
                dtmfDigits.setText(dtmf);
            }

            @Override
            public void onKeyUp(char key) {
                Call c = CallManager.primary();
                if (c != null) c.stopDtmfTone();
            }

            @Override
            public boolean onKeyLong(char key) { return false; }
        });
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "odialer:proximity");
        }
        handle(getIntent());
    }

    private View control(int id, int icon, int label) {
        View v = findViewById(id);
        ((ImageView) v.findViewById(R.id.ctl_icon)).setImageResource(icon);
        ((TextView) v.findViewById(R.id.ctl_label)).setText(label);
        v.findViewById(R.id.ctl_circle).setOnClickListener(this);
        v.findViewById(R.id.ctl_circle).setTag(id);
        return v;
    }

    private void setControl(View v, boolean activated, boolean enabled) {
        View circle = v.findViewById(R.id.ctl_circle);
        circle.setActivated(activated);
        circle.setEnabled(enabled);
        v.findViewById(R.id.ctl_icon).setEnabled(enabled);
        v.setAlpha(enabled ? 1f : 0.45f);
    }

    private void setControlIcon(View v, int icon, CharSequence label) {
        ((ImageView) v.findViewById(R.id.ctl_icon)).setImageResource(icon);
        ((TextView) v.findViewById(R.id.ctl_label)).setText(label);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handle(intent);
    }

    private void handle(Intent i) {
        if (i == null) return;
        if (ACTION_ANSWER.equals(i.getAction())) {
            CallManager.answer(CallManager.ringing());
            i.setAction(null);
        }
        if (i.getBooleanExtra(EXTRA_DIALPAD, false)) showKeypad(true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        CallManager.addListener(this);
        ending = false;
        update();
        Bg.main(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        CallManager.removeListener(this);
        Bg.cancel(tick);
        setProximity(false);
    }

    @Override
    public void onCallsChanged() { update(); }

    @Override
    public void onAudioChanged(CallAudioState state) { update(); }

    private void update() {
        Call p = CallManager.primary();
        if (p == null) { showEnded(); return; }
        ending = false;
        int st = CallManager.state(p);
        CallManager.Info info = CallManager.info(p);
        boolean conference = !p.getChildren().isEmpty() || p.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE);

        if (conference) {
            name.setText(R.string.conference_call);
            number.setText(getString(R.string.manage_conference) + " · " + p.getChildren().size());
        } else {
            name.setText(info.title(this));
            number.setText(info.subtitle(this));
        }
        number.setVisibility(TextUtils.isEmpty(number.getText()) ? View.GONE : View.VISIBLE);
        bindPhoto(conference ? null : info);

        PhoneAccountHandle h = p.getDetails().getAccountHandle();
        if (h != null && Sims.isMultiSim(this)) {
            simLabel.setVisibility(View.VISIBLE);
            simLabel.setText(getString(R.string.sim_n, Math.max(1, Sims.index(this, h.getId()))) + "  ·  " + Sims.label(this, h));
        } else simLabel.setVisibility(View.GONE);

        boolean ringing = st == Call.STATE_RINGING;
        incoming.setVisibility(ringing ? View.VISIBLE : View.GONE);
        controls.setVisibility(ringing ? View.GONE : View.VISIBLE);
        if (ringing) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            waiting.setVisibility(CallManager.active() != null ? View.VISIBLE : View.GONE);
            if (keypad.getVisibility() == View.VISIBLE) showKeypad(false);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }

        if (st == Call.STATE_SELECT_PHONE_ACCOUNT) askSim(p);

        // controls
        boolean active = st == Call.STATE_ACTIVE;
        boolean holding = st == Call.STATE_HOLDING;
        setControl(btnRecord, CallManager.isRecording(), active || CallManager.isRecording());
        setControl(btnHold, holding, (active || holding) && CallManager.canHold(p));
        setControlIcon(btnHold, holding ? R.drawable.ic_play : R.drawable.ic_pause, getString(holding ? R.string.resume : R.string.hold));
        Call other = CallManager.other(p);
        if (other != null) {
            setControlIcon(btnAdd, R.drawable.ic_merge, getString(R.string.merge));
            setControl(btnAdd, false, CallManager.canMerge(p) || CallManager.canMerge(other));
        } else {
            setControlIcon(btnAdd, R.drawable.ic_add_call, getString(R.string.add_call));
            setControl(btnAdd, false, active || holding);
        }
        setControl(btnMute, CallManager.isMuted(), !ringing);
        setControl(btnKeypad, keypad.getVisibility() == View.VISIBLE, !ringing);
        int route = CallManager.route();
        boolean multiRoute = (CallManager.routes() & (CallAudioState.ROUTE_BLUETOOTH | CallAudioState.ROUTE_WIRED_HEADSET)) != 0;
        int icon = R.drawable.ic_speaker;
        int label = R.string.speaker;
        if (multiRoute) {
            if (route == CallAudioState.ROUTE_BLUETOOTH) { icon = R.drawable.ic_bluetooth; label = R.string.bluetooth; }
            else if (route == CallAudioState.ROUTE_WIRED_HEADSET) { icon = R.drawable.ic_headset; label = R.string.wired_headset; }
            else if (route == CallAudioState.ROUTE_EARPIECE) { icon = R.drawable.ic_call; label = R.string.earpiece; }
        }
        setControlIcon(btnSpeaker, icon, getString(label));
        setControl(btnSpeaker, route == CallAudioState.ROUTE_SPEAKER || (multiRoute && route != CallAudioState.ROUTE_EARPIECE), true);

        // held call bar
        if (other != null && !ringing) {
            heldBar.setVisibility(View.VISIBLE);
            heldText.setText(getString(R.string.on_hold_with, CallManager.info(other).title(this)));
        } else heldBar.setVisibility(View.GONE);

        updateStatus();
        setProximity(!ringing && Prefs.proximity(this) && route == CallAudioState.ROUTE_EARPIECE
                && keypad.getVisibility() != View.VISIBLE && (active || st == Call.STATE_DIALING || st == Call.STATE_CONNECTING));
    }

    private void updateStatus() {
        Call p = CallManager.primary();
        if (p == null) return;
        int st = CallManager.state(p);
        String s;
        switch (st) {
            case Call.STATE_RINGING: s = getString(R.string.incoming_call); break;
            case Call.STATE_DIALING:
            case Call.STATE_CONNECTING:
            case Call.STATE_NEW:
            case Call.STATE_SELECT_PHONE_ACCOUNT: s = getString(R.string.calling); break;
            case Call.STATE_HOLDING: s = getString(R.string.on_hold); break;
            case Call.STATE_DISCONNECTING: s = getString(R.string.ending); break;
            case Call.STATE_DISCONNECTED: s = getString(R.string.call_ended); break;
            case Call.STATE_ACTIVE:
                long connect = p.getDetails().getConnectTimeMillis();
                s = connect > 0 ? Fmt.clock((System.currentTimeMillis() - connect) / 1000) : "";
                break;
            default: s = "";
        }
        if (CallManager.isRecording()) {
            recDot.setVisibility(View.VISIBLE);
            s = s + "   ·   " + getString(R.string.recording) + " " + Fmt.clock(RecorderService.elapsed());
        } else recDot.setVisibility(View.GONE);
        status.setText(s);
    }

    private void bindPhoto(CallManager.Info info) {
        String photo = info == null ? null : info.photo;
        String key = photo == null ? "" : photo;
        if (info != null) Avatar.bind(avatar, info.name, photo, TextUtils.isEmpty(info.name) ? info.number : info.name);
        else Avatar.bind(avatar, null, null, "conference");
        if (key.equals(boundPhoto)) return;
        boundPhoto = key;
        if (photo == null) {
            bgPhoto.setVisibility(View.GONE);
            bgScrim.setVisibility(View.GONE);
            return;
        }
        final String uri = photo;
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final Bitmap bm = Avatar.load(InCallActivity.this, uri);
                if (bm == null) return;
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        bgPhoto.setImageBitmap(bm);
                        if (Build.VERSION.SDK_INT >= 31) {
                            bgPhoto.setRenderEffect(RenderEffect.createBlurEffect(80f, 80f, Shader.TileMode.CLAMP));
                        }
                        bgPhoto.setVisibility(View.VISIBLE);
                        bgScrim.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private void showEnded() {
        if (ending) return;
        ending = true;
        setProximity(false);
        CallManager.Ended e = CallManager.lastEnded();
        if (e != null) {
            if (e.title != null) name.setText(e.title);
            String s = e.reason == null ? getString(R.string.call_ended) : e.reason.toString();
            if (e.durationSec > 0) s += "  " + Fmt.clock(e.durationSec);
            status.setText(s);
        } else status.setText(R.string.call_ended);
        recDot.setVisibility(View.GONE);
        incoming.setVisibility(View.GONE);
        keypad.setVisibility(View.GONE);
        heldBar.setVisibility(View.GONE);
        controls.setAlpha(0.4f);
        controls.setEnabled(false);
        Bg.mainDelayed(new Runnable() {
            @Override
            public void run() {
                if (CallManager.primary() == null && !isFinishing()) finishAndRemoveTask();
            }
        }, 1400);
    }

    private void setProximity(boolean on) {
        if (proximity == null) return;
        try {
            if (on && !proximity.isHeld()) proximity.acquire(4 * 60 * 60 * 1000L);
            else if (!on && proximity.isHeld()) proximity.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY);
        } catch (Exception ignored) { }
    }

    private void showKeypad(boolean show) {
        if ((keypad.getVisibility() == View.VISIBLE) == show) return;
        keypad.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            dtmf.setLength(0);
            dtmfDigits.setText("");
        }
        if (btnKeypad != null) update();
    }

    private boolean asking;

    private void askSim(final Call call) {
        if (asking) return;
        final List<PhoneAccountHandle> accts = new ArrayList<>(Sims.accounts(this));
        if (accts.isEmpty()) return;
        asking = true;
        Dial.chooseSim(this, accts, new Dial.SimChosen() {
            @Override
            public void onChosen(PhoneAccountHandle h) {
                asking = false;
                call.phoneAccountSelected(h, false);
            }
        });
    }

    private void quickReply(final Call call) {
        final List<String> items = new ArrayList<>(Prefs.quickResponses(this));
        items.add(getString(R.string.custom_message));
        new AlertDialog.Builder(this)
                .setTitle(R.string.reply)
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which < items.size() - 1) CallManager.reject(call, items.get(which));
                        else customReply(call);
                    }
                })
                .show();
    }

    private void customReply(final Call call) {
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        FrameLayout box = new FrameLayout(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(R.string.custom_message)
                .setView(box)
                .setPositiveButton(R.string.reply, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String t = et.getText().toString().trim();
                        CallManager.reject(call, t.length() > 0 ? t : null);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void manageConference(final Call conf) {
        final List<Call> kids = conf.getChildren();
        if (kids.isEmpty()) return;
        String[] names = new String[kids.size()];
        for (int i = 0; i < names.length; i++) names[i] = CallManager.info(kids.get(i)).title(this);
        new AlertDialog.Builder(this)
                .setTitle(R.string.conference_call)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        final Call kid = kids.get(which);
                        List<String> opts = new ArrayList<>();
                        final boolean canSplit = kid.getDetails().can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE);
                        final boolean canEnd = kid.getDetails().can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE);
                        if (canSplit) opts.add(getString(R.string.split));
                        if (canEnd) opts.add(getString(R.string.end_call));
                        if (opts.isEmpty()) return;
                        new AlertDialog.Builder(InCallActivity.this)
                                .setTitle(CallManager.info(kid).title(InCallActivity.this))
                                .setItems(opts.toArray(new String[0]), new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d2, int w) {
                                        if (canSplit && w == 0) kid.splitFromConference();
                                        else kid.disconnect();
                                    }
                                }).show();
                    }
                })
                .setNegativeButton(R.string.done, null)
                .show();
    }

    private void audioMenu(View anchor) {
        int mask = CallManager.routes();
        if ((mask & (CallAudioState.ROUTE_BLUETOOTH | CallAudioState.ROUTE_WIRED_HEADSET)) == 0) {
            CallManager.toggleSpeaker();
            return;
        }
        PopupMenu pm = new PopupMenu(this, anchor);
        if ((mask & CallAudioState.ROUTE_EARPIECE) != 0) pm.getMenu().add(0, CallAudioState.ROUTE_EARPIECE, 0, R.string.earpiece);
        if ((mask & CallAudioState.ROUTE_WIRED_HEADSET) != 0) pm.getMenu().add(0, CallAudioState.ROUTE_WIRED_HEADSET, 0, R.string.wired_headset);
        pm.getMenu().add(0, CallAudioState.ROUTE_SPEAKER, 0, R.string.speaker);
        final List<BluetoothDevice> devices = new ArrayList<>();
        CallAudioState a = CallManager.audio();
        if ((mask & CallAudioState.ROUTE_BLUETOOTH) != 0) {
            if (a != null && a.getSupportedBluetoothDevices() != null) devices.addAll(a.getSupportedBluetoothDevices());
            if (devices.isEmpty()) pm.getMenu().add(0, CallAudioState.ROUTE_BLUETOOTH, 0, R.string.bluetooth);
            for (int i = 0; i < devices.size(); i++) {
                String n = null;
                try {
                    if (Perms.has(this, Manifest.permission.BLUETOOTH_CONNECT) || Build.VERSION.SDK_INT < 31) n = devices.get(i).getName();
                } catch (SecurityException ignored) { }
                pm.getMenu().add(1, 100 + i, 0, TextUtils.isEmpty(n) ? getString(R.string.bluetooth) : n);
            }
        }
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                int id = item.getItemId();
                if (id >= 100 && CallManager.service != null) CallManager.service.requestBluetoothAudio(devices.get(id - 100));
                else CallManager.setRoute(id);
                return true;
            }
        });
        pm.show();
    }

    @Override
    public void onClick(View v) {
        Object tag = v.getTag();
        int id = tag instanceof Integer ? (Integer) tag : v.getId();
        Call p = CallManager.primary();
        if (id == R.id.btn_answer) CallManager.answer(CallManager.ringing());
        else if (id == R.id.btn_decline) CallManager.reject(CallManager.ringing(), null);
        else if (id == R.id.btn_reply) { if (CallManager.ringing() != null) quickReply(CallManager.ringing()); }
        else if (id == R.id.btn_remind) {
            Call r = CallManager.ringing();
            if (r != null) {
                CallManager.Info info = CallManager.info(r);
                CallActionReceiver.scheduleReminder(this, info.number, info.name);
                Ui.toast(this, R.string.reminder_set);
                CallManager.reject(r, null);
            }
        } else if (id == R.id.btn_end || id == R.id.btn_end_keypad) {
            CallManager.hangup(p);
            status.setText(R.string.ending);
        } else if (id == R.id.btn_end_answer) {
            Call act = CallManager.active();
            final Call r = CallManager.ringing();
            if (act != null) act.disconnect();
            Bg.mainDelayed(new Runnable() {
                @Override
                public void run() { CallManager.answer(r); }
            }, 400);
        } else if (id == R.id.btn_hold_answer) CallManager.answer(CallManager.ringing());
        else if (id == R.id.btn_swap) CallManager.swap(p);
        else if (id == R.id.btn_hide_keypad) showKeypad(false);
        else if (id == R.id.call_name) { if (p != null && !p.getChildren().isEmpty()) manageConference(p); }
        else if (id == R.id.btn_mute) CallManager.toggleMute();
        else if (id == R.id.btn_speaker) audioMenu(v);
        else if (id == R.id.btn_keypad) showKeypad(keypad.getVisibility() != View.VISIBLE);
        else if (id == R.id.btn_hold) CallManager.toggleHold(p);
        else if (id == R.id.btn_record) {
            if (!Perms.has(this, Manifest.permission.RECORD_AUDIO)) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, Perms.REQ_MIC);
                return;
            }
            CallManager.toggleRecording(CallManager.active() != null ? CallManager.active() : p);
        } else if (id == R.id.btn_add) {
            Call other = CallManager.other(p);
            if (other != null) {
                if (CallManager.canMerge(p)) CallManager.merge(p);
                else CallManager.merge(other);
            } else {
                startActivity(new Intent(this, MainActivity.class).putExtra(MainActivity.EXTRA_ADD_CALL, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == Perms.REQ_MIC) {
            if (Perms.has(this, Manifest.permission.RECORD_AUDIO)) CallManager.toggleRecording(CallManager.primary());
            else Ui.toast(this, R.string.mic_permission_needed);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                && CallManager.ringing() != null && Prefs.volumeSilence(this)) {
            CallManager.silenceRinger(this);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (keypad.getVisibility() == View.VISIBLE) { showKeypad(false); return; }
        if (CallManager.ringing() != null) return;
        super.onBackPressed();
    }
}
