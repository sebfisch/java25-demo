package sebfisch.ledger;

import java.time.Instant;

/**
 * A money movement on an account.
 *
 * Amounts are integer minor units (cents) to keep money arithmetic exact.
 * The three variants form a sum type in the style of the
 * <a href="https://sebfisch.github.io/java-data/">java-data</a> course.
 */
public sealed interface Transaction permits Deposit, Withdrawal, Transfer {

    long cents();

    Instant at();

    /**
     * The effect of this transaction on the account balance:
     * positive for deposits, negative for withdrawals and transfers.
     *
     * Uses unnamed patterns (JEP 456) to ignore components
     * that play no role in the computation.
     */
    default long signedCents() {
        return switch (this) {
            case Deposit(long cents, _) -> cents;
            case Withdrawal(long cents, _) -> -cents;
            case Transfer(_, long cents, _) -> -cents;
        };
    }

    default boolean isOutgoing() {
        return switch(this) {
            case Deposit _ -> false;
            case Withdrawal _ -> true;
            case Transfer _ -> true;
        };
    }
}
