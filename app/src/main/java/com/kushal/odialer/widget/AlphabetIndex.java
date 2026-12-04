package com.kushal.odialer.widget;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import com.kushal.odialer.R;
import com.kushal.odialer.util.Ui;

/** Vertical A–Z fast-scroll index shown at the right edge of the contacts list. */
public class AlphabetIndex extends View {
    public interface Listener {
        void onLetter(String letter);
        void onRelease();
    }

    public static final String[] LETTERS = {
            "★", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
            "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z", "#"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint active = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private int current = -1;
    private final int itemHeight;

    public AlphabetIndex(Context c) { this(c, null); }

    public AlphabetIndex(Context c, AttributeSet a) {
        super(c, a);
        itemHeight = Ui.dp(c, 17);
        paint.setTextSize(Ui.dp(c, 10.5f));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(c.getColor(R.color.od_text2));
        active.set(paint);
        active.setColor(c.getColor(R.color.od_accent));
        active.setFakeBoldText(true);
    }

    public void setListener(Listener l) { listener = l; }

    @Override
    protected void onMeasure(int w, int h) {
        int desired = itemHeight * LETTERS.length + getPaddingTop() + getPaddingBottom();
        int height = resolveSize(desired, h);
        setMeasuredDimension(resolveSize(Ui.dp(getContext(), 24), w), height);
    }

    private float step() {
        return (getHeight() - getPaddingTop() - getPaddingBottom()) / (float) LETTERS.length;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float step = step();
        float cx = getWidth() / 2f;
        for (int i = 0; i < LETTERS.length; i++) {
            float y = getPaddingTop() + step * i + step / 2f - (paint.descent() + paint.ascent()) / 2f;
            canvas.drawText(LETTERS[i], cx, y, i == current ? active : paint);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
            int i = (int) ((e.getY() - getPaddingTop()) / step());
            if (i < 0) i = 0;
            if (i >= LETTERS.length) i = LETTERS.length - 1;
            if (i != current) {
                current = i;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (listener != null) listener.onLetter(LETTERS[i]);
                invalidate();
            }
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            current = -1;
            invalidate();
            if (listener != null) listener.onRelease();
            return true;
        }
        return super.onTouchEvent(e);
    }
}
