package com.craftgpt;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** OpenAI-style chat API call (Google Gemini default). Game thread block kore na. */
final class AiClient {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    private static final String SYSTEM = "You are CraftGPT, a friendly AI built inside a Minecraft block machine. "
            + "Players may be young, so keep answers safe and age-appropriate. "
            + "Answer in at most 35 words. Use only English letters, digits and simple punctuation: "
            + "no emojis, no markdown, no Bengali script. If the player writes Bengali in Latin letters (Banglish), "
            + "reply in Banglish.";

    /** Player ke dekhanor moto error message. */
    static final class AiException extends RuntimeException {
        AiException(String message) {
            super(message);
        }
    }

    private AiClient() {}

    static CompletableFuture<String> ask(Config c, List<String[]> history, String question) {
        JsonArray messages = new JsonArray();
        messages.add(message("system", SYSTEM));
        for (String[] m : history) messages.add(message(m[0], m[1]));
        messages.add(message("user", question));

        JsonObject body = new JsonObject();
        body.addProperty("model", c.model);
        body.add("messages", messages);
        if (c.url.contains("generativelanguage")) body.addProperty("reasoning_effort", "low");

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(c.url))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        if (!c.apiKey.isEmpty()) request.header("Authorization", "Bearer " + c.apiKey);

        return HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply(AiClient::read);
    }

    private static JsonObject message(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }

    private static String read(HttpResponse<String> response) {
        int status = response.statusCode();
        if (status != 200) {
            System.out.println("[CraftGPT] API error " + status + ": " + response.body());
            throw new AiException(explain(status));
        }
        try {
            return JsonParser.parseString(response.body()).getAsJsonObject()
                    .getAsJsonArray("choices").get(0).getAsJsonObject()
                    .getAsJsonObject("message").get("content").getAsString().trim();
        } catch (RuntimeException e) {
            System.out.println("[CraftGPT] API er uttor bujhlam na: " + response.body());
            throw new AiException("AI theke khali uttor elo. Abar try koro.");
        }
    }

    private static String explain(int status) {
        if (status == 400 || status == 401 || status == 403) return "API key ta thik na. /craftgpt key diye abar dao.";
        if (status == 404) return "Model ta pawa jay ni. /craftgpt model diye onno model dao.";
        if (status == 429) return "Free limit shesh. Kichukkhon pore abar try koro.";
        return "AI server e shomossha (" + status + "). Pore try koro.";
    }
}
