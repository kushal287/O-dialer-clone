package com.kushal.odialer.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.provider.BlockedNumberContract;
import android.provider.BlockedNumberContract.BlockedNumbers;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;

/** System blocked-numbers list (writable by the default phone app). */
public final class Blocked {
    private Blocked() {}

    public static boolean canBlock(Context c) {
        try {
            return BlockedNumberContract.canCurrentUserBlockNumbers(c);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isBlocked(Context c, String number) {
        if (TextUtils.isEmpty(number)) return false;
        try {
            return BlockedNumberContract.isBlocked(c, number);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean block(Context c, String number) {
        if (TextUtils.isEmpty(number)) return false;
        try {
            ContentValues v = new ContentValues();
            v.put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number);
            return c.getContentResolver().insert(BlockedNumbers.CONTENT_URI, v) != null;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean unblock(Context c, String number) {
        try {
            return BlockedNumberContract.unblock(c, number) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static List<String> list(Context c) {
        List<String> out = new ArrayList<>();
        Cursor cu = null;
        try {
            cu = c.getContentResolver().query(BlockedNumbers.CONTENT_URI,
                    new String[]{BlockedNumbers.COLUMN_ID, BlockedNumbers.COLUMN_ORIGINAL_NUMBER}, null, null,
                    BlockedNumbers.COLUMN_ID + " DESC");
            if (cu != null) while (cu.moveToNext()) {
                String n = cu.getString(1);
                if (!TextUtils.isEmpty(n)) out.add(n);
            }
        } catch (Exception ignored) {
        } finally {
            if (cu != null) cu.close();
        }
        return out;
    }
}
