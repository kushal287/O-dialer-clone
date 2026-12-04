package com.kushal.odialer.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.SeekBar;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.data.ContactsRepo;
import com.kushal.odialer.data.Recordings;
import com.kushal.odialer.util.Bg;
import com.kushal.odialer.util.Dial;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Perms;
import com.kushal.odialer.util.Ui;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Lists call recordings stored in Music/Recordings/Call Recordings with an inline player. */
public class RecordingsActivity extends BaseActivity implements MiniPlayer.Listener {
    private LinearLayout container;
    private TextView empty;
    private View playerBar;
    private TextView playerTitle, playerPos, playerLen;
    private ImageButton playerToggle;
    private SeekBar seek;
    private final MiniPlayer player = new MiniPlayer();
    private final List<View> rows = new ArrayList<>();
    private final List<Recordings.Rec> recs = new ArrayList<>();
    private boolean seeking;
    private boolean askedPerm;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            Bg.mainDelayed(this, 300);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_scroll);
        setupToolbar(R.string.title_recordings);
        container = findViewById(R.id.container);
        empty = findViewById(R.id.empty);
        empty.setText(R.string.no_recordings);
        playerBar = findViewById(R.id.player_bar);
        playerTitle = findViewById(R.id.player_title);
        playerPos = findViewById(R.id.player_pos);
        playerLen = findViewById(R.id.player_len);
        playerToggle = findViewById(R.id.player_toggle);
        seek = findViewById(R.id.player_seek);
        player.setListener(this);
        playerToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { if (player.current() != null) player.toggle(RecordingsActivity.this, player.current()); }
        });
        findViewById(R.id.player_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { player.stop(); }
        });
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) playerPos.setText(Fmt.clock(p / 1000));
            }
            @Override
            public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            @Override
            public void onStopTrackingTouch(SeekBar s) { seeking = false; player.seek(s.getProgress()); }
        });

        String perm = Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE;
        if (!Perms.has(this, perm) && !askedPerm) {
            askedPerm = true;
            requestPermissions(new String[]{perm}, Perms.REQ_MEDIA);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player.isPlaying()) player.toggle(this, player.current());
    }

    @Override
    protected void onDestroy() {
        Bg.cancel(tick);
        player.setListener(null);
        player.stop();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        load();
    }

    private void load() {
        final android.content.Context app = getApplicationContext();
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final List<Recordings.Rec> list = Recordings.list(app, null);
                // Resolve current contact names where possible.
                if (Perms.canReadContacts(app)) {
                    for (Recordings.Rec r : list) {
                        if (TextUtils.isEmpty(r.number)) continue;
                        ContactsRepo.Info info = ContactsRepo.lookup(app, r.number);
                        if (info != null && !TextUtils.isEmpty(info.name)) r.label = info.name;
                    }
                }
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        show(list);
                    }
                });
            }
        });
    }

    private void show(List<Recordings.Rec> list) {
        recs.clear();
        recs.addAll(list);
        rows.clear();
        container.removeAllViews();
        empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        LinearLayout card = null;
        Calendar lastDay = null;
        for (final Recordings.Rec r : list) {
            Calendar day = Calendar.getInstance();
            day.setTimeInMillis(r.date);
            if (lastDay == null || !Fmt.sameDay(lastDay, day)) {
                container.addView(Rows.section(this, dayLabel(r.date)));
                card = Rows.card(this);
                container.addView(card);
                lastDay = day;
            }
            String title = TextUtils.isEmpty(r.label) ? getString(R.string.unknown) : r.label;
            StringBuilder sum = new StringBuilder();
            if (!TextUtils.isEmpty(r.number) && !r.number.equals(r.label)) sum.append(Fmt.number(this, r.number)).append("  ·  ");
            sum.append(Fmt.time(this, r.date));
            if (r.durationMs > 0) sum.append("  ·  ").append(Fmt.clock(r.durationMs / 1000));
            final View row = Rows.row(this, R.drawable.ic_wave, title, sum.toString(), new View.OnClickListener() {
                @Override
                public void onClick(View v) { play(r); }
            });
            Rows.setIconTint(row, getColor(R.color.od_accent));
            ImageButton more = Rows.endButton(row, R.drawable.ic_more_vert, new View.OnClickListener() {
                @Override
                public void onClick(View v) { menu(v, r); }
            });
            Ui.tint(more, getColor(R.color.od_text2));
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) { menu(v, r); return true; }
            });
            row.setTag(r.uri);
            rows.add(row);
            Rows.add(card, row);
        }
        onChanged(player.current(), player.isPlaying());
    }

    private String dayLabel(long ms) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        if (Fmt.sameDay(now, t)) return getString(R.string.today);
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (Fmt.sameDay(now, t)) return getString(R.string.yesterday);
        return DateFormat.getDateInstance(DateFormat.MEDIUM).format(new java.util.Date(ms));
    }

    private void play(Recordings.Rec r) {
        playerTitle.setText(TextUtils.isEmpty(r.label) ? r.fileName : r.label);
        player.toggle(this, r.uri);
    }

    private void menu(View anchor, final Recordings.Rec r) {
        PopupMenu pm = new PopupMenu(this, anchor);
        Menu m = pm.getMenu();
        m.add(0, 1, 0, R.string.share);
        if (!TextUtils.isEmpty(r.number)) m.add(0, 2, 0, R.string.call);
        if (!TextUtils.isEmpty(r.number)) m.add(0, 3, 0, R.string.view_contact);
        m.add(0, 4, 0, R.string.delete);
        pm.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                switch (item.getItemId()) {
                    case 1: share(r); break;
                    case 2: Dial.call(RecordingsActivity.this, r.number); break;
                    case 3: DetailsActivity.openNumber(RecordingsActivity.this, r.number); break;
                    case 4: confirmDelete(r); break;
                }
                return true;
            }
        });
        pm.show();
    }

    private void share(Recordings.Rec r) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/mp4");
            i.putExtra(Intent.EXTRA_STREAM, r.uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, getString(R.string.share)));
        } catch (Exception e) {
            Ui.toast(this, R.string.perm_denied);
        }
    }

    private void confirmDelete(final Recordings.Rec r) {
        new AlertDialog.Builder(this)
                .setMessage(R.string.delete_recording_q)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (r.uri.equals(player.current())) player.stop();
                        if (Recordings.delete(RecordingsActivity.this, r.uri)) load();
                        else Ui.toast(RecordingsActivity.this, R.string.perm_denied);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onChanged(Uri playing, boolean isPlaying) {
        for (View row : rows) {
            boolean cur = row.getTag() != null && row.getTag().equals(playing);
            ImageView icon = row.findViewById(R.id.row_icon);
            icon.setImageResource(cur ? (isPlaying ? R.drawable.ic_pause : R.drawable.ic_play) : R.drawable.ic_wave);
            Rows.setTitleColor(row, getColor(cur ? R.color.od_accent : R.color.od_text));
        }
        playerBar.setVisibility(playing == null ? View.GONE : View.VISIBLE);
        playerToggle.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        Bg.cancel(tick);
        if (playing != null) {
            int len = player.duration();
            seek.setMax(Math.max(1, len));
            playerLen.setText(Fmt.clock(len / 1000));
            updateProgress();
            if (isPlaying) Bg.mainDelayed(tick, 300);
        }
    }

    private void updateProgress() {
        if (seeking || player.current() == null) return;
        int p = player.position();
        seek.setProgress(p);
        playerPos.setText(Fmt.clock(p / 1000));
    }
}
