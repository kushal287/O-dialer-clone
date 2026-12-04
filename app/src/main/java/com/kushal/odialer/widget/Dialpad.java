package com.kushal.odialer.widget;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Ui;

/** 4x3 phone keypad. Used by the dialer and by the in-call DTMF keypad. */
public class Dialpad extends LinearLayout {
    public interface Listener {
        void onKeyDown(char key);
        void onKeyUp(char key);
        boolean onKeyLong(char key);
    }

    private static final char[] KEYS = {'1', '2', '3', '4', '5', '6', '7', '8', '9', '*', '0', '#'};
    private static final String[] LETTERS = {"", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", ""};

    private Listener listener;
    private boolean dark;
    private boolean haptics = true;
    private int keyHeight;

    public Dialpad(Context context) { this(context, null); }

    public Dialpad(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        keyHeight = Ui.dp(context, 64);
        build();
    }

    public void setListener(Listener l) { listener = l; }
    public void setHaptics(boolean on) { haptics = on; }

    /** White-on-dark style for the in-call screen. */
    public void setDark(boolean d, int keyHeightDp) {
        dark = d;
        keyHeight = Ui.dp(getContext(), keyHeightDp);
        removeAllViews();
        build();
    }

    private void build() {
        Context c = getContext();
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(HORIZONTAL);
            for (int k = 0; k < 3; k++) {
                int i = r * 3 + k;
                View key = makeKey(c, KEYS[i], LETTERS[i]);
                LayoutParams lp = new LayoutParams(0, keyHeight, 1f);
                row.addView(key, lp);
            }
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private View makeKey(Context c, final char ch, String letters) {
        LinearLayout key = new LinearLayout(c);
        key.setOrientation(VERTICAL);
        key.setGravity(Gravity.CENTER);
        key.setBackgroundResource(dark ? R.drawable.ripple_key_dark : R.drawable.ripple_key);
        key.setClickable(true);
        key.setFocusable(true);
        key.setContentDescription(String.valueOf(ch));
        int textColor = dark ? 0xFFFFFFFF : c.getColor(R.color.od_text);
        int subColor = dark ? 0x99FFFFFF : c.getColor(R.color.od_text2);

        TextView digit = new TextView(c);
        digit.setText(String.valueOf(ch));
        digit.setTextColor(textColor);
        digit.setIncludeFontPadding(false);
        digit.setGravity(Gravity.CENTER);
        boolean symbol = ch == '*' || ch == '#';
        digit.setTextSize(TypedValue.COMPLEX_UNIT_SP, symbol ? 30 : 30);
        digit.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        key.addView(digit, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        if (ch == '1') {
            ImageView vm = new ImageView(c);
            vm.setImageResource(R.drawable.ic_voicemail);
            vm.setImageTintList(ColorStateList.valueOf(subColor));
            int s = Ui.dp(c, 14);
            LayoutParams lp = new LayoutParams(s, s);
            lp.topMargin = Ui.dp(c, 1);
            key.addView(vm, lp);
        } else {
            TextView sub = new TextView(c);
            sub.setText(letters.length() == 0 ? " " : letters);
            sub.setTextColor(subColor);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, ch == '0' ? 13 : 10);
            sub.setLetterSpacing(0.12f);
            sub.setIncludeFontPadding(false);
            sub.setGravity(Gravity.CENTER);
            LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 2);
            key.addView(sub, lp);
        }

        key.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    if (haptics) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    if (listener != null) listener.onKeyDown(ch);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    if (listener != null) listener.onKeyUp(ch);
                }
                return false;
            }
        });
        key.setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                return listener != null && listener.onKeyLong(ch);
            }
        });
        return key;
    }
}
