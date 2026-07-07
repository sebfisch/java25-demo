package sebfisch.ledger;

import java.time.Instant;
import java.util.Locale;

/**
 * Money sent to another account.
 *
 * Shows both homes for construction logic since JEP 513:
 * invariants in the compact constructor,
 * derivation in a convenience constructor whose statements
 * run before the delegating {@code this(...)} call.
 */
public record Transfer(String counterparty, long cents, Instant at) implements Transaction {

    public Transfer {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + cents);
        }
        if (counterparty.isBlank()) {
            throw new IllegalArgumentException("counterparty must not be blank");
        }
    }

    /**
     * Normalizes the counterparty before delegating to the canonical constructor.
     * The statement before {@code this(...)} is legal since JEP 513.
     */
    public Transfer(String counterparty, long cents) {
        final String normalized = counterparty.strip().toUpperCase(Locale.ROOT);
        this(normalized, cents, Instant.now());
    }
}
