package com.kushal.odialer.data;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.FrameLayout;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Fmt;
import com.kushal.odialer.util.Ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** User tags for unknown numbers ("Fraud", "Delivery", …), shown in recents and on incoming calls. */
public final class Marks {
    private Marks() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("number_marks", Context.MODE_PRIVATE);
    }

    public static String get(Context c, String number) {
        String k = Fmt.key(number);
        if (TextUtils.isEmpty(k)) return null;
        return sp(c).getString(k, null);
    }

    public static void set(Context c, String number, String label) {
        String k = Fmt.key(number);
        if (TextUtils.isEmpty(k)) return;
        if (TextUtils.isEmpty(label)) sp(c).edit().remove(k).apply();
        else sp(c).edit().putString(k, label.trim()).apply();
    }

    /** Shows the "Mark number" chooser; {@code after} runs when the mark changed. */
    public static void choose(final Activity a, final String number, final Runnable after) {
        final List<String> labels = new ArrayList<>(Arrays.asList(a.getResources().getStringArray(R.array.mark_labels)));
        final int customIdx = labels.size();
        labels.add(a.getString(R.string.mark_custom));
        final boolean marked = get(a, number) != null;
        final int removeIdx = labels.size();
        if (marked) labels.add(a.getString(R.string.mark_remove));
        new AlertDialog.Builder(a)
                .setTitle(R.string.mark_number)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == customIdx) {
                            custom(a, number, after);
                            return;
                        }
                        set(a, number, marked && which == removeIdx ? null : labels.get(which));
                        if (after != null) after.run();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static void custom(final Activity a, final String number, final Runnable after) {
        final EditText et = new EditText(a);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        et.setSingleLine(true);
        String cur = get(a, number);
        if (cur != null) { et.setText(cur); et.setSelection(cur.length()); }
        FrameLayout box = new FrameLayout(a);
        int p = Ui.dp(a, 22);
        box.setPadding(p, Ui.dp(a, 8), p, 0);
        box.addView(et);
        new AlertDialog.Builder(a)
                .setTitle(R.string.mark_number)
                .setView(box)
                .setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String s = et.getText().toString().trim();
                        if (s.length() == 0) return;
                        set(a, number, s);
                        if (after != null) after.run();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        Ui.showKeyboard(et);
    }
}
