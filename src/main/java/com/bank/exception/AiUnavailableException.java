package com.bank.exception;

/** The AI service could not answer: AI is switched off, the key is wrong, the quota is used up, or the network is down. */
public class AiUnavailableException extends BankException {

    public AiUnavailableException(String message) {
        super(message);
    }
}
