package com.kushal.odialer.util;

import java.text.Normalizer;

/** Smart-dial (T9) helpers. */
public final class T9 {
    private T9() {}

    public static char digit(char ch) {
        ch = Character.toLowerCase(ch);
        if (ch >= '0' && ch <= '9') return ch;
        switch (ch) {
            case 'a': case 'b': case 'c': return '2';
            case 'd': case 'e': case 'f': return '3';
            case 'g': case 'h': case 'i': return '4';
            case 'j': case 'k': case 'l': return '5';
            case 'm': case 'n': case 'o': return '6';
            case 'p': case 'q': case 'r': case 's': return '7';
            case 't': case 'u': case 'v': return '8';
            case 'w': case 'x': case 'y': case 'z': return '9';
            case '+': return '0';
            default: return 0;
        }
    }

    private static char base(char ch) {
        if (ch < 128) return ch;
        String n = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD);
        return n.length() > 0 ? n.charAt(0) : ch;
    }

    /** A match result: priority (lower is better) and highlighted range in the source text. */
    public static final class Match {
        public final int score;
        public final int start;
        public final int end;
        public final boolean[] marks; // per char highlight (for initials)

        Match(int score, int start, int end, boolean[] marks) {
            this.score = score;
            this.start = start;
            this.end = end;
            this.marks = marks;
        }
    }

    /** Matches the T9 query against a person's name. Returns null when it does not match. */
    public static Match matchName(String name, String query) {
        if (name == null || query == null || query.length() == 0) return null;
        int n = name.length();
        char[] digits = new char[n];
        StringBuilder seq = new StringBuilder();
        int[] seqIdx = new int[n];
        int sc = 0;
        for (int i = 0; i < n; i++) {
            char d = digit(base(name.charAt(i)));
            digits[i] = d;
            if (d != 0) { seq.append(d); seqIdx[sc++] = i; }
        }
        // 1. prefix of any word
        for (int i = 0; i < n; i++) {
            boolean wordStart = digits[i] != 0 && (i == 0 || digits[i - 1] == 0);
            if (!wordStart) continue;
            int qi = 0, j = i;
            while (j < n && qi < query.length()) {
                if (digits[j] == 0) { j++; continue; }
                if (digits[j] != query.charAt(qi)) break;
                qi++; j++;
            }
            if (qi == query.length()) return new Match(i == 0 ? 0 : 1, i, j, null);
        }
        // 2. initials
        boolean[] marks = new boolean[n];
        int qi = 0;
        for (int i = 0; i < n && qi < query.length(); i++) {
            boolean wordStart = digits[i] != 0 && (i == 0 || digits[i - 1] == 0);
            if (wordStart && digits[i] == query.charAt(qi)) { marks[i] = true; qi++; }
        }
        if (qi == query.length() && query.length() > 1) return new Match(2, -1, -1, marks);
        // 3. anywhere in name
        int pos = seq.indexOf(query);
        if (pos >= 0 && query.length() > 1) {
            int s = seqIdx[pos];
            int e = seqIdx[pos + query.length() - 1] + 1;
            return new Match(4, s, e, null);
        }
        return null;
    }

    /** Matches query digits inside a phone number. Returns highlighted range in the raw number. */
    public static Match matchNumber(String number, String query) {
        if (number == null || query == null || query.length() == 0) return null;
        StringBuilder seq = new StringBuilder();
        int[] idx = new int[number.length()];
        int c = 0;
        for (int i = 0; i < number.length(); i++) {
            char ch = number.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '+' || ch == '*' || ch == '#') { seq.append(ch); idx[c++] = i; }
        }
        String q = query;
        int pos = seq.indexOf(q);
        if (pos < 0) return null;
        return new Match(pos == 0 ? 3 : 5, idx[pos], idx[pos + q.length() - 1] + 1, null);
    }
}
