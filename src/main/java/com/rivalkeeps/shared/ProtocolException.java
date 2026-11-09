package com.rivalkeeps.shared;

/**
 * Thrown when a line or field does not match the protocol. The server answers with ERROR,
 * and the client drops the line and logs it.
 */
public class ProtocolException extends RuntimeException {

    public ProtocolException(String message) {
        super(message);
    }
}
