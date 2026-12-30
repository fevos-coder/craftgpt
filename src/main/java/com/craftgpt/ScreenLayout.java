package com.craftgpt;

import java.util.ArrayList;
import java.util.List;

/** Screen e ki dekhabe tar hishab. grid[row][col] = true mane ujjal (lekha) block. Minecraft er upor nirbhor kore na. */
public final class ScreenLayout {
    public static final int W = 127, H = 85;
    public static final int LINE_CHARS = 20;      // ek line e koto okkhor
    public static final int QUESTION_LINES = 2;
    public static final int ANSWER_LINES = 4;     // ek page e answer er line

    private ScreenLayout() {}

    public static boolean[][] render(String question, List<String> answer, String status) {
        boolean[][] g = new boolean[H][W];
        cube(g, 7, 2);
        text(g, "CraftGPT", 25, 2, 2);

        List<String> q = wrap(question, LINE_CHARS);
        if (q.size() > QUESTION_LINES) {
            q = new ArrayList<>(q.subList(0, QUESTION_LINES));
            String last = q.get(QUESTION_LINES - 1);
            if (last.length() > LINE_CHARS - 3) last = last.substring(0, LINE_CHARS - 3);
            q.set(QUESTION_LINES - 1, last + "...");
        }
        for (int i = 0; i < q.size(); i++) {                 // question dan dike
            text(g, q.get(i), W - 3 - width(q.get(i)), 20 + i * 9, 1);
        }
        for (int i = 0; i < answer.size() && i < ANSWER_LINES; i++) {   // answer bam dike
            text(g, answer.get(i), 3, 41 + i * 9, 1);
        }
        if (!status.isEmpty()) text(g, status, W - 3 - width(status), 77, 1);
        return g;
    }

    private static int width(String s) {
        return s.isEmpty() ? 0 : s.length() * 6 - 1;
    }

    private static void text(boolean[][] g, String s, int x, int y, int scale) {
        for (int i = 0; i < s.length(); i++) {
            int[] rows = PixelFont.glyph(s.charAt(i));
            for (int r = 0; r < PixelFont.HEIGHT; r++) {
                for (int c = 0; c < PixelFont.WIDTH; c++) {
                    if ((rows[r] & (1 << (PixelFont.WIDTH - 1 - c))) == 0) continue;
                    for (int dy = 0; dy < scale; dy++) {
                        for (int dx = 0; dx < scale; dx++) {
                            set(g, x + (i * 6 + c) * scale + dx, y + r * scale + dy);
                        }
                    }
                }
            }
        }
    }

    /** CraftGPT er moto chhoto 3D cube icon (13 x 14). */
    private static void cube(boolean[][] g, int x, int y) {
        int[][] lines = {
                {6, 0, 0, 3}, {6, 0, 12, 3}, {0, 3, 6, 6}, {12, 3, 6, 6},
                {0, 3, 0, 10}, {12, 3, 12, 10}, {0, 10, 6, 13}, {12, 10, 6, 13}, {6, 6, 6, 13}
        };
        for (int[] l : lines) line(g, x + l[0], y + l[1], x + l[2], y + l[3]);
    }

    private static void line(boolean[][] g, int x0, int y0, int x1, int y1) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            set(g, Math.round(x0 + (x1 - x0) * (i / (float) steps)), Math.round(y0 + (y1 - y0) * (i / (float) steps)));
        }
    }

    private static void set(boolean[][] g, int x, int y) {
        if (x >= 0 && x < W && y >= 0 && y < H) g[y][x] = true;
    }

    /** Screen e dekhano jay emon okkhor e bodlay (boro hater, emoji/markdown bad). */
    public static String sanitize(String s) {
        s = s.replace('\u2019', '\'').replace('\u2018', '\'').replace('\u201c', '"').replace('\u201d', '"')
                .replace('\u2013', '-').replace('\u2014', '-').replace("\u2026", "...").replace('\u00d7', 'X')
                .replace("**", "").replace("`", "").replace("#", "");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toUpperCase(s.charAt(i));
            if (Character.isWhitespace(c)) c = ' ';
            if (!PixelFont.supports(c)) continue;
            if (c == ' ' && (out.length() == 0 || out.charAt(out.length() - 1) == ' ')) continue;
            out.append(c);
        }
        return out.toString().trim();
    }

    /** Word wrap. Onek boro shobdo ke kete dey. */
    public static List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            while (word.length() > max) {
                if (cur.length() > 0) {
                    lines.add(cur.toString());
                    cur.setLength(0);
                }
                lines.add(word.substring(0, max));
                word = word.substring(max);
            }
            if (word.isEmpty()) continue;
            if (cur.length() > 0 && cur.length() + 1 + word.length() > max) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return lines;
    }
}
