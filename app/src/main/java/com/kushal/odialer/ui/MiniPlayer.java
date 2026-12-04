package com.kushal.odialer.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Ui;

/** Single shared MediaPlayer for in-app playback of recordings. */
public final class MiniPlayer {
    public interface Listener { void onChanged(Uri playing, boolean isPlaying); }

    private MediaPlayer mp;
    private Uri current;
    private Listener listener;

    public void setListener(Listener l) { listener = l; }
    public Uri current() { return current; }
    public boolean isPlaying() { return mp != null && mp.isPlaying(); }
    public int position() { return mp == null ? 0 : mp.getCurrentPosition(); }
    public int duration() { return mp == null ? 0 : mp.getDuration(); }

    public void seek(int ms) { if (mp != null) mp.seekTo(ms); }

    public void toggle(Context c, Uri uri) {
        if (uri.equals(current) && mp != null) {
            if (mp.isPlaying()) mp.pause(); else mp.start();
            notifyChanged();
            return;
        }
        stop();
        try {
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(c, uri);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer m) { stop(); }
            });
            mp.prepare();
            mp.start();
            current = uri;
        } catch (Exception e) {
            stop();
            Ui.toast(c, R.string.recording_failed);
        }
        notifyChanged();
    }

    public void stop() {
        if (mp != null) {
            try { mp.release(); } catch (Exception ignored) { }
        }
        mp = null;
        current = null;
        notifyChanged();
    }

    private void notifyChanged() {
        if (listener != null) listener.onChanged(current, isPlaying());
    }
}
