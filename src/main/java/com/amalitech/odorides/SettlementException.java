package com.amalitech.odorides;

/**
 * Thrown when the day's settlement cannot be trusted: a file can't be read, a line is
 * malformed, or a trip appears twice. No earnings are reported when this is thrown,
 * because a partial or doubtful total must never be mistaken for a correct one.
 */
public class SettlementException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SettlementException(String message) {
        super(message);
    }

    public SettlementException(String message, Throwable cause) {
        super(message, cause);
    }
}
