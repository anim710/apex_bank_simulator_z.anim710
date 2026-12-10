package com.bank.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import com.bank.exception.AiUnavailableException;

/**
 * Calls Google's Gemini API (Interactions endpoint) over plain HTTPS.
 * Requests are sent with "store": false, so Google does not keep the conversation for later turns.
 */
public final class GeminiClient implements AiClient {

    static final URI ENDPOINT = URI.create("https://generativelanguage.googleapis.com/v1beta/interactions");
    /** Room for a short answer plus any thinking the model does first. */
    static final int MAX_OUTPUT_TOKENS = 2048;

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final int LOGGED_BODY_CHARS = 500;
    private static final Logger LOG = Logger.getLogger(GeminiClient.class.getName());

    private final HttpClient http;
    private final String apiKey;
    private final String model;

    public GeminiClient(String apiKey, String model) {
        this.http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String generate(String instructions, String prompt) throws AiUnavailableException {
        HttpRequest request = HttpRequest.newBuilder(ENDPOINT)
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(model, instructions, prompt)))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Gemini request failed", e);
            throw new AiUnavailableException("Could not reach the AI service. Check your internet connection.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiUnavailableException("The AI request was cancelled.");
        }
        if (response.statusCode() != 200) {
            String body = response.body();
            LOG.warning("Gemini returned HTTP " + response.statusCode() + ": "
                    + body.substring(0, Math.min(body.length(), LOGGED_BODY_CHARS)));
            throw new AiUnavailableException(messageFor(response.statusCode()));
        }
        return parseReply(response.body());
    }

    static String requestBody(String model, String instructions, String prompt) {
        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("max_output_tokens", MAX_OUTPUT_TOKENS);
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.addProperty("store", false);
        body.addProperty("system_instruction", instructions);
        body.addProperty("input", prompt);
        body.add("generation_config", generationConfig);
        return body.toString();
    }

    /** Joins the text of every "model_output" step; other steps (such as thoughts) are skipped. */
    static String parseReply(String json) throws AiUnavailableException {
        StringBuilder text = new StringBuilder();
        try {
            JsonArray steps = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("steps");
            if (steps != null) {
                for (JsonElement step : steps) {
                    JsonObject stepObject = step.getAsJsonObject();
                    if ("model_output".equals(stringOrNull(stepObject, "type"))
                            && stepObject.get("content") instanceof JsonArray content) {
                        for (JsonElement part : content) {
                            JsonObject partObject = part.getAsJsonObject();
                            if ("text".equals(stringOrNull(partObject, "type"))) {
                                text.append(stringOrNull(partObject, "text"));
                            }
                        }
                    }
                }
            }
        } catch (JsonParseException | IllegalStateException | ClassCastException e) {
            LOG.log(Level.WARNING, "Could not read the Gemini reply", e);
            throw new AiUnavailableException("The AI service sent an answer this app could not read.");
        }
        if (text.toString().isBlank()) {
            throw new AiUnavailableException("The AI service returned an empty answer. Try again.");
        }
        return text.toString().trim();
    }

    static String messageFor(int statusCode) {
        return switch (statusCode) {
            case 400, 401, 403 -> "The AI service refused the request. Check ai.api.key and ai.model in app.properties.";
            case 404 -> "The AI model was not found. Check ai.model in app.properties.";
            case 429 -> "The free AI limit has been reached. Try again later.";
            default -> "The AI service is not available right now. Try again later.";
        };
    }

    private static String stringOrNull(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }
}
