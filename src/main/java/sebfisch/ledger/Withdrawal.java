package sebfisch.ledger;

import java.time.Instant;

/**
 * Money taken out of the account.
 *
 * Validation lives in a static factory, the pre-Java-25 workaround.
 * Task T3.2 refactors it into a flexible constructor (JEP 513).
 */
public record Withdrawal(long cents, Instant at) implements Transaction {

    public Withdrawal {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + cents);
        }
    }

    /** Creates a withdrawal of the given positive amount, stamped with the current time. */
    public Withdrawal(long cents) {
        this(cents, Instant.now());
    }
}
