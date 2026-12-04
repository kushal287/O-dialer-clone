package com.kushal.odialer.call;

import android.Manifest;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.DisconnectCause;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.text.TextUtils;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Prefs;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Central state for all calls handed to us by Telecom. Main thread only. */
public final class CallManager {
    public interface Listener {
        void onCallsChanged();
        void onAudioChanged(CallAudioState state);
    }

    /** Per-call caller information. */
    public static final class Info {
        public String number;
        public String name;
        public String photo;
        public String label;
        public long contactId = -1;
        public boolean lookedUp;
        public boolean wasActive;
        public boolean autoRecordChecked;
        public boolean incoming;
        public int presentation = TelecomManager.PRESENTATION_ALLOWED;

        public String title(Context c) {
            if (!TextUtils.isEmpty(name)) return name;
            if (presentation == TelecomManager.PRESENTATION_RESTRICTED) return c.getString(R.string.private_number);
            if (presentation == TelecomManager.PRESENTATION_PAYPHONE) return c.getString(R.string.payphone);
            if (TextUtils.isEmpty(number)) return c.getString(R.string.unknown);
            return Fmt.number(c, number);
        }

        public String subtitle(Context c) {
            if (TextUtils.isEmpty(name) && !TextUtils.isEmpty(number)) {
                String mark = com.kushal.odialer.data.Marks.get(c, number);
                if (mark != null) return mark;
            }
            if (TextUtils.isEmpty(name) || TextUtils.isEmpty(number)) return label == null ? "" : label;
            return (label == null ? "" : label + "  ") + Fmt.number(c, number);
        }
    }

    /** What the UI shows briefly after the last call ends. */
    public static final class Ended {
        public String title;
        public String photo;
        public CharSequence reason;
        public long durationSec;
    }

    private static Context app;
    static ODInCallService service;
    private static final List<Call> calls = new ArrayList<>();
    private static final Map<Call, Info> infos = new HashMap<>();
    private static final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private static CallAudioState audio;
    private static Ended lastEnded;
    private static Call recordingCall;

    private CallManager() {}

    private static final Call.Callback CALLBACK = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            onState(call, state);
            changed();
        }

        @Override public void onDetailsChanged(Call call, Call.Details details) { changed(); }
        @Override public void onChildrenChanged(Call call, List<Call> children) { changed(); }
        @Override public void onParentChanged(Call call, Call parent) { changed(); }
        @Override public void onConferenceableCallsChanged(Call call, List<Call> c) { changed(); }
    };

    public static void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    static void changed() {
        for (Listener l : listeners) l.onCallsChanged();
        if (app != null) CallNotifier.update(app);
    }

    // ---------------- Telecom hooks ----------------

    static void onCallAdded(Context c, Call call) {
        app = c.getApplicationContext();
        calls.add(call);
        call.registerCallback(CALLBACK);
        final Info info = new Info();
        Call.Details d = call.getDetails();
        Uri h = d.getHandle();
        info.number = h == null ? null : h.getSchemeSpecificPart();
        info.presentation = d.getHandlePresentation();
        info.incoming = state(call) == Call.STATE_RINGING
                || (Build.VERSION.SDK_INT >= 29 && d.getCallDirection() == Call.Details.DIRECTION_INCOMING);
        if (!TextUtils.isEmpty(d.getCallerDisplayName())) info.name = d.getCallerDisplayName();
        infos.put(call, info);
        lookup(info);
        lastEnded = null;
        changed();
    }

    static void onCallRemoved(Call call) {
        call.unregisterCallback(CALLBACK);
        calls.remove(call);
        Info info = infos.remove(call);
        if (call == recordingCall) stopRecording();
        if (calls.isEmpty()) {
            Ended e = new Ended();
            if (info != null && app != null) {
                e.title = info.title(app);
                e.photo = info.photo;
            }
            DisconnectCause dc = call.getDetails().getDisconnectCause();
            e.reason = causeText(dc);
            long connect = call.getDetails().getConnectTimeMillis();
            if (connect > 0) e.durationSec = (System.currentTimeMillis() - connect) / 1000;
            lastEnded = e;
        }
        changed();
    }

    static void onAudio(CallAudioState s) {
        audio = s;
        for (Listener l : listeners) l.onAudioChanged(s);
        if (app != null) CallNotifier.update(app);
    }

    private static void lookup(final Info info) {
        if (TextUtils.isEmpty(info.number) || app == null) { info.lookedUp = true; return; }
        final Context c = app;
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final ContactsRepo.Info ci = ContactsRepo.lookup(c, info.number);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        info.lookedUp = true;
                        if (ci != null) {
                            info.name = ci.name;
                            info.photo = ci.photoUri;
                            info.contactId = ci.contactId;
                            info.label = ContactsRepo.phoneLabel(c, ci.type, ci.label);
                        }
                        changed();
                    }
                });
            }
        });
    }

    private static void onState(Call call, int state) {
        Info info = infos.get(call);
        if (info == null || app == null) return;
        if (state == Call.STATE_ACTIVE && !info.wasActive) {
            info.wasActive = true;
            if (!info.incoming && Prefs.vibrateConnect(app)) Ui.vibrate(app, 80);
            maybeAutoRecord(call, info);
        }
        if (state == Call.STATE_DISCONNECTED && info.wasActive && Prefs.vibrateEnd(app)) Ui.vibrate(app, 60);
        if (state != Call.STATE_RINGING && service != null) service.stopFlip();
    }

    private static void maybeAutoRecord(final Call call, final Info info) {
        if (info.autoRecordChecked) return;
        info.autoRecordChecked = true;
        final Context c = app;
        String mode = Prefs.autoRecord(c);
        if ("off".equals(mode) || recordingCall != null || !Perms.has(c, Manifest.permission.RECORD_AUDIO)) return;
        boolean rec;
        if ("all".equals(mode)) rec = true;
        else if ("unknown".equals(mode)) rec = info.lookedUp ? info.contactId < 0 : ContactsRepo.lookup(c, info.number) == null;
        else {
            rec = false;
            for (String n : Prefs.autoRecordNumbers(c)) if (Fmt.same(n, info.number)) { rec = true; break; }
        }
        if (rec) startRecording(call);
    }

    private static CharSequence causeText(DisconnectCause dc) {
        if (app == null) return null;
        if (dc != null) {
            if (dc.getCode() == DisconnectCause.BUSY) return app.getString(R.string.busy);
            if (dc.getCode() == DisconnectCause.REJECTED) return app.getString(R.string.call_rejected);
            if (!TextUtils.isEmpty(dc.getLabel())) return dc.getLabel();
        }
        return app.getString(R.string.call_ended);
    }

    // ---------------- Queries ----------------

    public static int state(Call c) {
        if (c == null) return Call.STATE_DISCONNECTED;
        if (Build.VERSION.SDK_INT >= 31) return c.getDetails().getState();
        return c.getState();
    }

    public static List<Call> all() { return new ArrayList<>(calls); }

    /** Calls that are not children of a conference. */
    public static List<Call> topLevel() {
        List<Call> out = new ArrayList<>();
        for (Call c : calls) if (c.getParent() == null && state(c) != Call.STATE_DISCONNECTED) out.add(c);
        return out;
    }

    public static boolean hasCalls() { return !calls.isEmpty(); }

    public static Call ringing() {
        for (Call c : topLevel()) if (state(c) == Call.STATE_RINGING) return c;
        return null;
    }

    /** The call the UI should focus on. */
    public static Call primary() {
        List<Call> top = topLevel();
        for (Call c : top) if (state(c) == Call.STATE_RINGING) return c;
        for (Call c : top) {
            int s = state(c);
            if (s == Call.STATE_ACTIVE || s == Call.STATE_DIALING || s == Call.STATE_CONNECTING
                    || s == Call.STATE_NEW || s == Call.STATE_SELECT_PHONE_ACCOUNT || s == Call.STATE_PULLING_CALL) return c;
        }
        for (Call c : top) if (state(c) == Call.STATE_HOLDING) return c;
        if (!top.isEmpty()) return top.get(0);
        return calls.isEmpty() ? null : calls.get(0);
    }

    /** Another top-level call besides {@code primary} (usually the held one). */
    public static Call other(Call primary) {
        for (Call c : topLevel()) if (c != primary && state(c) != Call.STATE_RINGING) return c;
        return null;
    }

    public static Call active() {
        for (Call c : topLevel()) if (state(c) == Call.STATE_ACTIVE) return c;
        return null;
    }

    public static Info info(Call c) {
        Info i = infos.get(c);
        return i == null ? new Info() : i;
    }

    public static Ended lastEnded() { return lastEnded; }
    public static CallAudioState audio() { return audio; }
    public static Context app() { return app; }

    public static boolean isMuted() { return audio != null && audio.isMuted(); }
    public static int route() { return audio == null ? CallAudioState.ROUTE_EARPIECE : audio.getRoute(); }
    public static int routes() { return audio == null ? CallAudioState.ROUTE_EARPIECE | CallAudioState.ROUTE_SPEAKER : audio.getSupportedRouteMask(); }

    // ---------------- Actions ----------------

    public static void answer(Call c) {
        if (c != null) c.answer(VideoProfile.STATE_AUDIO_ONLY);
    }

    public static void reject(Call c, String message) {
        if (c == null) return;
        if (message != null) c.reject(true, message);
        else c.reject(false, null);
    }

    public static void hangup(Call c) {
        if (c == null) return;
        if (state(c) == Call.STATE_RINGING) c.reject(false, null);
        else c.disconnect();
    }

    public static void toggleHold(Call c) {
        if (c == null) return;
        if (state(c) == Call.STATE_HOLDING) c.unhold();
        else c.hold();
    }

    public static boolean canHold(Call c) {
        return c != null && (c.getDetails().can(Call.Details.CAPABILITY_HOLD) || c.getDetails().can(Call.Details.CAPABILITY_SUPPORT_HOLD));
    }

    public static boolean canMerge(Call c) {
        return c != null && (!c.getConferenceableCalls().isEmpty() || c.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE));
    }

    public static void merge(Call c) {
        if (c == null) return;
        List<Call> conf = c.getConferenceableCalls();
        if (!conf.isEmpty()) c.conference(conf.get(0));
        else if (c.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) c.mergeConference();
    }

    public static void swap(Call primary) {
        if (primary != null && primary.getDetails().can(Call.Details.CAPABILITY_SWAP_CONFERENCE)) {
            primary.swapConference();
            return;
        }
        Call other = other(primary);
        if (other != null && state(other) == Call.STATE_HOLDING) other.unhold();
        else if (primary != null && state(primary) == Call.STATE_HOLDING) primary.unhold();
    }

    public static void setMuted(boolean m) { if (service != null) service.setMuted(m); }
    public static void toggleMute() { setMuted(!isMuted()); }

    @SuppressWarnings("deprecation")
    public static void setRoute(int route) { if (service != null) service.setAudioRoute(route); }

    public static void toggleSpeaker() {
        if (route() == CallAudioState.ROUTE_SPEAKER) {
            int mask = routes();
            if ((mask & CallAudioState.ROUTE_BLUETOOTH) != 0) setRoute(CallAudioState.ROUTE_BLUETOOTH);
            else if ((mask & CallAudioState.ROUTE_WIRED_HEADSET) != 0) setRoute(CallAudioState.ROUTE_WIRED_HEADSET);
            else setRoute(CallAudioState.ROUTE_EARPIECE);
        } else setRoute(CallAudioState.ROUTE_SPEAKER);
    }

    public static void silenceRinger(Context c) {
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            tm.silenceRinger();
        } catch (Exception ignored) { }
    }

    // ---------------- Recording ----------------

    public static boolean isRecording() { return RecorderService.isRecording(); }

    public static void startRecording(Call c) {
        if (app == null || c == null) return;
        Info info = info(c);
        recordingCall = c;
        String label = TextUtils.isEmpty(info.name) ? info.number : info.name;
        RecorderService.start(app, info.number, label);
        if (Prefs.recordSpeaker(app)) setRoute(CallAudioState.ROUTE_SPEAKER);
        changed();
    }

    public static void stopRecording() {
        recordingCall = null;
        if (app != null && RecorderService.isRecording()) RecorderService.stop(app);
        changed();
    }

    public static void toggleRecording(Call c) {
        if (isRecording()) stopRecording();
        else startRecording(c);
    }
}
