package com.kushal.odialer.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.LruCache;
import android.widget.ImageView;

import com.kushal.odialer.R;

import java.io.InputStream;

/** Contact avatars: photo when available, otherwise a coloured letter tile. */
public final class Avatar {
    private static final int[] COLORS = {
            0xFF5B8DEF, 0xFF3FB57E, 0xFFF2994A, 0xFF9B6CE8, 0xFFE56B8E, 0xFF35AFC2, 0xFFE0A030, 0xFF7486A0
    };
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private Avatar() {}

    public static int colorFor(String seed) {
        if (TextUtils.isEmpty(seed)) return COLORS[7];
        return COLORS[Math.abs(seed.hashCode()) % COLORS.length];
    }

    public static Drawable letter(Context c, String name, String seed) {
        return new LetterDrawable(c, Fmt.initial(name), colorFor(seed == null ? name : seed));
    }

    /** Binds an avatar to an ImageView, loading the photo asynchronously. */
    public static void bind(final ImageView iv, String name, final String photoUri, String seed) {
        final Context c = iv.getContext();
        Ui.circle(iv);
        iv.setImageDrawable(letter(c, name, seed));
        iv.setTag(R.id.tag_photo, photoUri);
        if (TextUtils.isEmpty(photoUri) || !Prefs.showPhotos(c)) return;
        Bitmap cached = CACHE.get(photoUri);
        if (cached != null) { iv.setImageBitmap(cached); return; }
        Bg.run(new Runnable() {
            @Override
            public void run() {
                final Bitmap bm = load(c, photoUri);
                if (bm == null) return;
                CACHE.put(photoUri, bm);
                Bg.main(new Runnable() {
                    @Override
                    public void run() {
                        if (photoUri.equals(iv.getTag(R.id.tag_photo))) iv.setImageBitmap(bm);
                    }
                });
            }
        });
    }

    public static Bitmap load(Context c, String uri) {
        if (uri == null) return null;
        Bitmap cached = CACHE.get(uri);
        if (cached != null) return cached;
        InputStream in = null;
        try {
            in = c.getContentResolver().openInputStream(Uri.parse(uri));
            Bitmap bm = in == null ? null : BitmapFactory.decodeStream(in);
            if (bm != null) CACHE.put(uri, bm);
            return bm;
        } catch (Exception e) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
    }

    public static void clearCache() { CACHE.evictAll(); }

    /** Round coloured tile with a letter, or a person glyph when no letter is available. */
    static final class LetterDrawable extends Drawable {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String letter;
        private final Drawable person;
        private final Rect bounds = new Rect();

        LetterDrawable(Context c, String letter, int color) {
            this.letter = letter;
            bg.setColor(color);
            fg.setColor(0xFFFFFFFF);
            fg.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            fg.setTextAlign(Paint.Align.CENTER);
            if (TextUtils.isEmpty(letter)) {
                person = c.getDrawable(R.drawable.ic_person).mutate();
                person.setTint(0xFFFFFFFF);
            } else person = null;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY();
            float r = Math.min(b.width(), b.height()) / 2f;
            canvas.drawCircle(cx, cy, r, bg);
            if (person != null) {
                int s = Math.round(r * 1.1f);
                person.setBounds(Math.round(cx - s / 2f), Math.round(cy - s / 2f), Math.round(cx + s / 2f), Math.round(cy + s / 2f));
                person.draw(canvas);
            } else {
                fg.setTextSize(r * 0.9f);
                fg.getTextBounds(letter, 0, letter.length(), bounds);
                canvas.drawText(letter, cx, cy - bounds.exactCenterY(), fg);
            }
        }

        @Override public void setAlpha(int alpha) { bg.setAlpha(alpha); fg.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bg.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
