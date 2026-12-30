package com.craftgpt;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;

public class CraftGptMod implements ModInitializer {
    private static Machine machine;
    private static Config config;
    private static final List<String[]> HISTORY = new ArrayList<>();  // {role, content}
    private static boolean waiting;
    private static int delay;                                         // offline uttor er "bhaba" shomoy
    private static Runnable delayed;

    @Override
    public void onInitialize() {
        config = Config.load();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            reset();
            machine = Machine.load(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> reset());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (machine != null) machine.tick();
            if (delayed != null && --delay <= 0) {
                Runnable r = delayed;
                delayed = null;
                r.run();
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.getPlayer(),
                "\u00a76CraftGPT ready! \u00a7e/craftgpt build\u00a7f diye machine banao, tarpor \u00a7e/ask <question>\u00a7f. Help: \u00a7e/craftgpt"));

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
            dispatcher.register(Commands.literal("craftgpt")
                    .executes(CraftGptMod::help)
                    .then(Commands.literal("build").executes(CraftGptMod::build))
                    .then(Commands.literal("remove").executes(CraftGptMod::remove))
                    .then(Commands.literal("key").then(Commands.argument("value", StringArgumentType.greedyString())
                            .executes(CraftGptMod::setKey)))
                    .then(Commands.literal("model").then(Commands.argument("value", StringArgumentType.greedyString())
                            .executes(CraftGptMod::setModel)))
                    .then(Commands.literal("url").then(Commands.argument("value", StringArgumentType.greedyString())
                            .executes(CraftGptMod::setUrl))));
            dispatcher.register(Commands.literal("ask")
                    .then(Commands.argument("question", StringArgumentType.greedyString()).executes(CraftGptMod::ask)));
        });
    }

    private static void reset() {
        machine = null;
        waiting = false;
        delayed = null;
        HISTORY.clear();
    }

    private static void tell(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text), false);
    }

    private static void say(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
    }

    private static int help(CommandContext<CommandSourceStack> ctx) {
        say(ctx, "\u00a76--- CraftGPT ---\n\u00a7e/craftgpt build\u00a7f : samne machine banao (Superflat e bhalo)\n"
                + "\u00a7e/ask <question>\u00a7f : question koro\n"
                + "\u00a7e/craftgpt key <API KEY>\u00a7f : real AI chalu koro\n"
                + "\u00a7e/craftgpt remove\u00a7f : machine muche felo\n"
                + "\u00a77Mode: " + (config.online() ? "real AI (" + config.model + ")" : "offline (key nai)"));
        return 1;
    }

    private static int build(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return 0;
        ServerLevel level = (ServerLevel) player.level();
        if (level != ctx.getSource().getServer().overworld()) {
            say(ctx, "\u00a7cMachine shudhu Overworld e banano jay.");
            return 0;
        }
        if (machine != null) {
            say(ctx, "\u00a7cEkta machine already ache. Age /craftgpt remove koro.");
            return 0;
        }
        machine = Machine.createInFrontOf(level, player.getX(), player.getY(), player.getZ(), player.getYRot());
        say(ctx, "\u00a7aMachine banano shuru! Samne 55 block dure takao.");
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> ctx) {
        if (machine == null) {
            say(ctx, "\u00a7cKono machine nai.");
            return 0;
        }
        machine.remove();
        machine = null;
        say(ctx, "\u00a7aMachine muche felechi.");
        return 1;
    }

    private static int setKey(CommandContext<CommandSourceStack> ctx) {
        config.apiKey = StringArgumentType.getString(ctx, "value").trim();
        config.save();
        say(ctx, "\u00a7aAPI key save hoyeche. Ekhon /ask koro. Key karo sathe share koro na!");
        return 1;
    }

    private static int setModel(CommandContext<CommandSourceStack> ctx) {
        config.model = StringArgumentType.getString(ctx, "value").trim();
        config.save();
        say(ctx, "\u00a7aModel: " + config.model);
        return 1;
    }

    private static int setUrl(CommandContext<CommandSourceStack> ctx) {
        String url = StringArgumentType.getString(ctx, "value").trim();
        try {
            String oldHost = URI.create(config.url).getHost();
            String newHost = URI.create(url).getHost();
            if (newHost == null) throw new IllegalArgumentException();
            if (!newHost.equals(oldHost) && !config.apiKey.isEmpty()) {
                config.apiKey = "";                 // ek jaygar key onno server e jeno na jay
                say(ctx, "\u00a7eNotun server, tai purono key muche dilam. Lagle abar key dao.");
            }
        } catch (IllegalArgumentException e) {
            say(ctx, "\u00a7cURL ta thik na.");
            return 0;
        }
        config.url = url;
        config.save();
        say(ctx, "\u00a7aURL: " + url);
        return 1;
    }

    private static int ask(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return 0;
        String question = StringArgumentType.getString(ctx, "question").trim();
        if (waiting) {
            say(ctx, "\u00a7cAge er question er uttor ashche, ektu opekkha koro.");
            return 0;
        }
        waiting = true;
        MinecraftServer server = ctx.getSource().getServer();
        UUID id = player.getUUID();
        tell(player, "\u00a77You: " + question);
        if (machine != null) machine.ask(question);

        if (config.online()) {
            try {
                AiClient.ask(config, new ArrayList<>(HISTORY), question).whenComplete((answer, error) ->
                        server.execute(() -> deliver(server, id, question, answer, error)));
            } catch (RuntimeException e) {          // jemon bhul URL
                deliver(server, id, question, null, e);
            }
        } else {
            delay = 30;
            delayed = () -> deliver(server, id, question, OfflineBrain.answer(question), null);
        }
        return 1;
    }

    private static void deliver(MinecraftServer server, UUID id, String question, String answer, Throwable error) {
        waiting = false;
        if (error != null) {
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            if (cause instanceof AiClient.AiException) {
                answer = cause.getMessage();
            } else {
                System.out.println("[CraftGPT] " + cause);
                answer = "AI server e connect kora gelo na. Internet check koro.";
            }
        } else {
            answer = answer.replace("**", "").replace("`", "");
            HISTORY.add(new String[]{"user", question});
            HISTORY.add(new String[]{"assistant", answer});
            while (HISTORY.size() > 8) HISTORY.remove(0);   // shesh 4 ta question mone rakhe
        }
        if (machine != null) machine.answer(answer);
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) tell(player, "\u00a76[CraftGPT] \u00a7f" + answer);
    }
}
