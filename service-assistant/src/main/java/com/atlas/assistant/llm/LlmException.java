package com.atlas.assistant.llm;

/** The language model could not answer (network, HTTP error, bad answer, or its circuit breaker is open). */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
