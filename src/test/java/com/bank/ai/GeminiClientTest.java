package com.bank.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import com.bank.exception.AiUnavailableException;

/** Checks the JSON sent to and read from Gemini, without calling the real service. */
class GeminiClientTest {

    @Test
    void requestHasModelInstructionsPromptAndNoStorage() {
        JsonObject body = JsonParser.parseString(
                GeminiClient.requestBody("gemini-test", "Be brief.", "Say \"hi\"\nplease")).getAsJsonObject();

        assertEquals("gemini-test", body.get("model").getAsString());
        assertEquals("Be brief.", body.get("system_instruction").getAsString());
        assertEquals("Say \"hi\"\nplease", body.get("input").getAsString());
        assertFalse(body.get("store").getAsBoolean());
        assertEquals(GeminiClient.MAX_OUTPUT_TOKENS,
                body.getAsJsonObject("generation_config").get("max_output_tokens").getAsInt());
    }

    @Test
    void readsTheTextOfModelOutputStepsOnly() throws Exception {
        String reply = """
                {"status": "completed", "steps": [
                  {"type": "user_input", "content": [{"type": "text", "text": "question"}]},
                  {"type": "thought", "content": [{"type": "text", "text": "thinking..."}]},
                  {"type": "model_output", "content": [{"type": "text", "text": "Hello! "},
                                                       {"type": "text", "text": "All good."}]}
                ]}""";

        assertEquals("Hello! All good.", GeminiClient.parseReply(reply));
    }

    @Test
    void emptyOrBrokenRepliesBecomeAFriendlyError() {
        assertThrows(AiUnavailableException.class, () -> GeminiClient.parseReply("{\"steps\": []}"));
        assertThrows(AiUnavailableException.class, () -> GeminiClient.parseReply("not json"));
        assertThrows(AiUnavailableException.class, () -> GeminiClient.parseReply("[1, 2]"));
    }

    @Test
    void errorMessagesTellTheUserWhatToCheck() {
        assertTrue(GeminiClient.messageFor(400).contains("ai.api.key"));
        assertTrue(GeminiClient.messageFor(404).contains("ai.model"));
        assertTrue(GeminiClient.messageFor(429).contains("limit"));
        assertTrue(GeminiClient.messageFor(503).contains("not available"));
    }
}
