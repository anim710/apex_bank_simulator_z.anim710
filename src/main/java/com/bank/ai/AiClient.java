package com.bank.ai;

import com.bank.exception.AiUnavailableException;

/** Sends one question to a text AI and returns its answer. Tests use a fake, so they never call a real service. */
public interface AiClient {

    /**
     * @param instructions how the AI should behave (its role, length and style of the answer)
     * @param prompt       the question, with the data it needs
     */
    String generate(String instructions, String prompt) throws AiUnavailableException;
}
