package com.sporty.betsettlement.application.port;

/**
 * Thrown when a message could not be handed over to the message broker.
 */
public class MessagePublishingException extends RuntimeException {

    public MessagePublishingException(String message) {
        super(message);
    }

    public MessagePublishingException(String message, Throwable cause) {
        super(message, cause);
    }
}
