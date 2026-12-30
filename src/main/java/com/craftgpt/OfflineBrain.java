package com.craftgpt;

import java.util.Locale;

/** API key na thakle ei chhoto "offline dimag" kaj kore: hisab, greeting ar kichu Minecraft fact. */
public final class OfflineBrain {
    private static final String[][] FACTS = {
            {"diamond", "Diamond shobcheye beshi pawa jay Y = -58 er kachhe. Iron ba tar upor er pickaxe lage."},
            {"netherite", "Ancient debris Nether e Y = 15 er kachhe khojo. 4 scrap + 4 gold = 1 netherite ingot."},
            {"iron", "Iron cave ar pahare prochur pawa jay. Stone pickaxe diye bhango, furnace e gola."},
            {"crafting table", "4 ta plank 2x2 te rakhlei crafting table."},
            {"furnace", "8 ta cobblestone crafting table e gol kore rakho, majhkhane khali."},
            {"torch", "Upore coal ba charcoal, niche stick. 4 ta torch pabe."},
            {"nether portal", "Obsidian diye 4x5 frame banao (kona bad, 10 block), flint and steel diye jalao."},
            {"creeper", "Creeper kachhe ashle phete jay. Dur theke bow diye maro, biral dekhle bhoy pay."},
            {"ender dragon", "Age End crystal gulo vango, tarpor dragon ke maro. Bed o bow onek kaje lage."},
            {"elytra", "Ender dragon marar por End city r ship e elytra pawa jay."},
            {"enchant", "Enchanting table er charpashe 15 ta bookshelf rakhle level 30 enchant pawa jay."},
            {"villager", "Villager er shamne job block rakhle job pay. Emerald diye trade koro."},
    };

    private OfflineBrain() {}

    public static String answer(String question) {
        String q = question.toLowerCase(Locale.ROOT).trim();
        String math = math(q);
        if (math != null) return math;
        if (has(q, "hi") || has(q, "hello") || has(q, "hey") || q.contains("salam")) return "Hello! Ami CraftGPT. Ki jante chao?";
        if (q.contains("kemon")) return "Ami bhalo achi, redstone gulo gorom ache! Tumi kemon acho?";
        if (q.contains("who are you") || q.contains("tumi ke") || q.contains("your name") || q.contains("nam ki"))
            return "Ami CraftGPT, block diye banano ekta AI machine.";
        for (String[] f : FACTS) {
            if (q.contains(f[0])) return f[1];
        }
        return "Offline mode e eta jani na. /craftgpt key <API KEY> dile ami shob question er answer dite parbo.";
    }

    private static boolean has(String q, String word) {
        for (String w : q.split("[^a-z]+")) {
            if (w.equals(word)) return true;
        }
        return false;
    }

    /** "12 * (3 + 4)" er moto hisab. Hisab na hole null. */
    static String math(String q) {
        String e = q.replace("what is", "").replace("koto", "").replace("?", "").replace("=", "")
                .replace('x', '*').replace(" ", "");
        if (!e.matches("[0-9+\\-*/().]+") || !e.matches(".*[0-9].*") || !e.matches(".*[0-9)][+\\-*/].*")) return null;
        try {
            int[] i = {0};
            double v = expr(e, i);
            if (i[0] != e.length() || Double.isNaN(v) || Double.isInfinite(v)) return "Ei hisab ta kora jay na.";
            String r = v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : String.format(Locale.ROOT, "%.4f", v);
            return e + " = " + r;
        } catch (RuntimeException ex) {
            return "Ei hisab ta bujhte parini.";
        }
    }

    private static double expr(String s, int[] i) {
        double v = term(s, i);
        while (i[0] < s.length() && (s.charAt(i[0]) == '+' || s.charAt(i[0]) == '-')) {
            char op = s.charAt(i[0]++);
            double r = term(s, i);
            v = op == '+' ? v + r : v - r;
        }
        return v;
    }

    private static double term(String s, int[] i) {
        double v = factor(s, i);
        while (i[0] < s.length() && (s.charAt(i[0]) == '*' || s.charAt(i[0]) == '/')) {
            char op = s.charAt(i[0]++);
            double r = factor(s, i);
            v = op == '*' ? v * r : v / r;
        }
        return v;
    }

    private static double factor(String s, int[] i) {
        char c = s.charAt(i[0]);
        if (c == '-') {
            i[0]++;
            return -factor(s, i);
        }
        if (c == '(') {
            i[0]++;
            double v = expr(s, i);
            if (s.charAt(i[0]++) != ')') throw new IllegalArgumentException();
            return v;
        }
        int start = i[0];
        while (i[0] < s.length() && (Character.isDigit(s.charAt(i[0])) || s.charAt(i[0]) == '.')) i[0]++;
        return Double.parseDouble(s.substring(start, i[0]));
    }
}
