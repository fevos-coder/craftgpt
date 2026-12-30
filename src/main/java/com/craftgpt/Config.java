package com.craftgpt;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/craftgpt.properties : API key, url, model. */
final class Config {
    static final String DEFAULT_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
    static final String DEFAULT_MODEL = "gemini-3.8-flash";

    String apiKey = "";
    String url = DEFAULT_URL;
    String model = DEFAULT_MODEL;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("craftgpt.properties");
    }

    static Config load() {
        Config c = new Config();
        Properties p = new Properties();
        if (Files.exists(file())) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                System.out.println("[CraftGPT] config porte parlam na: " + e.getMessage());
            }
        }
        c.apiKey = p.getProperty("api_key", "").trim();
        c.url = p.getProperty("api_url", DEFAULT_URL).trim();
        c.model = p.getProperty("model", DEFAULT_MODEL).trim();
        return c;
    }

    void save() {
        Properties p = new Properties();
        p.setProperty("api_key", apiKey);
        p.setProperty("api_url", url);
        p.setProperty("model", model);
        try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            p.store(w, "CraftGPT settings. API key karo sathe share koro na!");
        } catch (IOException e) {
            System.out.println("[CraftGPT] config save hoy ni: " + e.getMessage());
        }
    }

    /** Real AI use kora jabe kina (key ache, ba nijer PC te cholchi emon local AI). */
    boolean online() {
        return !apiKey.isEmpty() || url.startsWith("http://localhost") || url.startsWith("http://127.0.0.1");
    }
}
