package sebfisch.ledger;

import java.time.Instant;

/**
 * Money added to the account.
 *
 * Note that nothing stops a negative deposit yet — task T3.1 adds validation.
 */
public record Deposit(long cents, Instant at) implements Transaction {

    public Deposit {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + cents);
        }
    }

    /** Convenience constructor stamping the current time. */
    public Deposit(long cents) {
        this(cents, Instant.now());
    }
}
