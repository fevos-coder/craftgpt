package com.craftgpt;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** Block diye banano CraftGPT machine: screen + computer rack + keyboard. */
final class Machine {
    private static final int FLAGS = 2 | 16;                 // client ke pathao, neighbour update nai
    private static final int[] DX = {0, -1, 0, 1};           // 0 south, 1 west, 2 north, 3 east
    private static final int[] DZ = {1, 0, -1, 0};
    private static final int BASE = 3;                       // screen er niche er uchchota
    private static final int W = ScreenLayout.W, H = ScreenLayout.H;
    private static final int BLOCKS_PER_TICK = 600;

    private record Part(int col, int up, int depth, String block, boolean lamp) {}

    private final ServerLevel level;
    private final int ox, oy, oz, dir;
    private final Deque<Part> buildQueue = new ArrayDeque<>();
    private final List<BlockPos> lamps = new ArrayList<>();
    private final Map<String, BlockState> states = new HashMap<>();

    private boolean[][] shown;                               // screen e ekhon ki ache (null = jani na)
    private boolean thinking;
    private String question = "";
    private List<String> lines = List.of();
    private int page, revealed, hold, ticks;

    private Machine(ServerLevel level, int ox, int oy, int oz, int dir) {
        this.level = level;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
        this.dir = dir;
        for (Part p : blueprint()) {
            if (p.lamp()) lamps.add(at(p.col(), p.up(), p.depth()));
        }
    }

    /** Player er samne (distance 55 block) screen rekhe notun machine. */
    static Machine createInFrontOf(ServerLevel level, double px, double py, double pz, float yaw) {
        int dir = Math.floorMod(Math.round(yaw / 90f), 4);
        int rx = -DZ[dir], rz = DX[dir];
        int ox = (int) Math.floor(px) + DX[dir] * 55 - rx * (W / 2);
        int oz = (int) Math.floor(pz) + DZ[dir] * 55 - rz * (W / 2);
        Machine m = new Machine(level, ox, (int) Math.floor(py), oz, dir);
        List<Part> parts = m.blueprint();
        parts.sort(Comparator.comparingInt(Part::up).thenComparingInt(Part::col));   // niche theke upore banay
        m.buildQueue.addAll(parts);
        m.save();
        return m;
    }

    // ------------------------------------------------------------------ design
    private static List<Part> blueprint() {
        List<Part> out = new ArrayList<>();
        // screen + kalo frame
        for (int row = -2; row < H + 2; row++) {
            for (int col = -2; col < W + 2; col++) {
                boolean inside = row >= 0 && row < H && col >= 0 && col < W;
                out.add(new Part(col, BASE + (H - 1 - row), 0, inside ? "brown_terracotta" : "black_concrete", false));
            }
        }
        for (int col = -2; col < W + 2; col++) out.add(new Part(col, 0, 0, "gray_concrete", false));
        for (int col = 0; col < W; col += 14) {              // pichone support
            for (int up = 0; up < BASE + H; up++) out.add(new Part(col, up, 1, "gray_concrete", false));
        }
        // dui pase computer rack (CraftGPT er layer gulo)
        String[] bands = {"purple_concrete", "blue_concrete", "cyan_concrete", "lime_concrete",
                "yellow_concrete", "orange_concrete"};
        int[] starts = {-34, -25, -16, W + 10, W + 19, W + 28};
        for (int start : starts) {
            for (int up = 0; up < 36; up++) {
                for (int c = 0; c < 6; c++) {
                    for (int d = -6; d <= 1; d++) {
                        boolean shell = c == 0 || c == 5 || d == -6 || d == 1 || up == 35;
                        if (!shell) continue;
                        boolean lamp = d == -6 && (c == 2 || c == 3) && up % 4 == 2;
                        out.add(new Part(start + c, up, d, lamp ? "redstone_lamp" : bands[(up / 4) % bands.length], lamp));
                    }
                }
            }
        }
        // mati te "cable"
        for (int col = -10; col < W + 10; col++) out.add(new Part(col, 0, -3, "red_concrete", false));
        // screen er samne keyboard
        int mid = W / 2;
        for (int col = mid - 24; col <= mid + 24; col++) {
            for (int d = -16; d <= -10; d++) {
                out.add(new Part(col, 0, d, "black_concrete", false));
                boolean edge = col == mid - 24 || col == mid + 24;
                if (edge && d % 2 == 0) out.add(new Part(col, 1, d, "redstone_lamp", true));
                else if (!edge && Math.floorMod(col - mid, 3) != 0 && d % 2 != 0) {
                    out.add(new Part(col, 1, d, "light_gray_concrete", false));
                }
            }
        }
        return out;
    }

    private BlockPos at(int col, int up, int depth) {
        int rx = -DZ[dir], rz = DX[dir];                     // player er dan dik
        return new BlockPos(ox + rx * col + DX[dir] * depth, oy + up, oz + rz * col + DZ[dir] * depth);
    }

    private BlockState state(String id) {
        return states.computeIfAbsent(id, k -> BuiltInRegistries.BLOCK
                .getValue(Identifier.fromNamespaceAndPath("minecraft", k)).defaultBlockState());
    }

    private void set(BlockPos pos, String block) {
        if (pos.getY() < level.getMinY() || pos.getY() > level.getMaxY()) return;
        level.setBlock(pos, state(block), FLAGS);
    }

    boolean building() {
        return !buildQueue.isEmpty();
    }

    void remove() {
        buildQueue.clear();
        for (Part p : blueprint()) set(at(p.col(), p.up(), p.depth()), "air");
        deleteSaved();
    }

    // ------------------------------------------------------------------ question / answer
    void ask(String q) {
        question = ScreenLayout.sanitize(q);
        lines = List.of();
        thinking = true;
    }

    void answer(String text) {
        thinking = false;
        lines = ScreenLayout.wrap(ScreenLayout.sanitize(text), ScreenLayout.LINE_CHARS);
        page = 0;
        revealed = 0;
        hold = 0;
        idleLamps();
        sound("block.beacon.activate", 1.4f);
    }

    void tick() {
        ticks++;
        if (!buildQueue.isEmpty()) {
            for (int i = 0; i < BLOCKS_PER_TICK && !buildQueue.isEmpty(); i++) {
                Part p = buildQueue.poll();
                set(at(p.col(), p.up(), p.depth()), p.block());
            }
            if (ticks % 4 == 0) sound("block.stone.place", 1.0f);
            if (buildQueue.isEmpty()) {
                shown = new boolean[H][W];                   // screen ekhon pura brown
                if (!thinking && lines.isEmpty()) answer("Hello! /ask likhe jekono question jiggesh koro.");
            }
            return;
        }
        if (thinking) {
            if (ticks % 3 == 0) flickerLamps();
            if (ticks % 8 == 0) {
                draw(List.of(), "THINKING" + ".".repeat((ticks / 8) % 4));
                sound("block.note_block.bit", 0.8f + level.getRandom().nextInt(8) * 0.1f);
            }
            return;
        }
        if (lines.isEmpty()) return;

        int per = ScreenLayout.ANSWER_LINES;
        int pages = (lines.size() + per - 1) / per;
        List<String> pageLines = lines.subList(page * per, Math.min(lines.size(), (page + 1) * per));
        int total = 0;
        for (String s : pageLines) total += s.length();

        if (revealed < total) {                              // AI er moto ektu ektu kore likhe
            if (ticks % 2 == 0) {
                revealed = Math.min(total, revealed + 3);
                List<String> partial = new ArrayList<>();
                int left = revealed;
                for (String s : pageLines) {
                    if (left <= 0) break;
                    partial.add(s.substring(0, Math.min(left, s.length())));
                    left -= s.length();
                }
                draw(partial, pages > 1 ? "PAGE " + (page + 1) + "/" + pages : "");
                if (ticks % 4 == 0) sound("block.note_block.hat", 1.6f);
            }
        } else if (pages > 1 && ++hold >= 140) {             // 7 sec por porer page
            page = (page + 1) % pages;
            revealed = 0;
            hold = 0;
        }
    }

    private void draw(List<String> answerLines, String status) {
        boolean[][] next = ScreenLayout.render(question, answerLines, status);
        for (int row = 0; row < H; row++) {
            for (int col = 0; col < W; col++) {
                if (shown == null || shown[row][col] != next[row][col]) {
                    set(at(col, BASE + (H - 1 - row), 0), next[row][col] ? "pearlescent_froglight" : "brown_terracotta");
                }
            }
        }
        shown = next;
    }

    private void flickerLamps() {
        String[] glow = {"ochre_froglight", "verdant_froglight", "pearlescent_froglight", "redstone_lamp", "redstone_lamp"};
        for (BlockPos pos : lamps) set(pos, glow[level.getRandom().nextInt(glow.length)]);
    }

    private void idleLamps() {
        for (int i = 0; i < lamps.size(); i++) set(lamps.get(i), i % 5 == 0 ? "pearlescent_froglight" : "redstone_lamp");
    }

    private void sound(String id, float pitch) {
        SoundEvent s = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.fromNamespaceAndPath("minecraft", id));
        BlockPos k = at(W / 2, 2, -13);                      // keyboard er jayga
        if (s != null) level.playSound(null, k.getX(), k.getY(), k.getZ(), s, SoundSource.PLAYERS, 3f, pitch);
    }

    // ------------------------------------------------------------------ save / load (world seed onujayi)
    private static Path saveFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("craftgpt-machines.properties");
    }

    private static Properties readSaved() {
        Properties p = new Properties();
        if (Files.exists(saveFile())) {
            try (Reader r = Files.newBufferedReader(saveFile(), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                System.out.println("[CraftGPT] " + e.getMessage());
            }
        }
        return p;
    }

    private static void writeSaved(Properties p) {
        try (Writer w = Files.newBufferedWriter(saveFile(), StandardCharsets.UTF_8)) {
            p.store(w, "CraftGPT machine positions");
        } catch (IOException e) {
            System.out.println("[CraftGPT] " + e.getMessage());
        }
    }

    private void save() {
        Properties p = readSaved();
        p.setProperty(Long.toString(level.getSeed()), ox + "," + oy + "," + oz + "," + dir);
        writeSaved(p);
    }

    private void deleteSaved() {
        Properties p = readSaved();
        p.remove(Long.toString(level.getSeed()));
        writeSaved(p);
    }

    /** Ei world e age machine banano thakle ferot dey, na hole null. */
    static Machine load(MinecraftServer server) {
        ServerLevel world = server.overworld();
        String v = readSaved().getProperty(Long.toString(world.getSeed()));
        if (v == null) return null;
        try {
            String[] s = v.split(",");
            return new Machine(world, Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2]),
                    Integer.parseInt(s[3]));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
