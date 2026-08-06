package sebfisch.ledger;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

class TransactionTests {

    private static final Instant AT = Instant.parse("2025-01-03T10:00:00Z");

    @Test
    void depositsCountPositively() {
        assertEquals(1500, new Deposit(1500, AT).signedCents());
    }

    @Test
    void withdrawalsCountNegatively() {
        assertEquals(-300, new Withdrawal(300, AT).signedCents());
    }

    @Test
    void transfersCountNegatively() {
        assertEquals(-600, new Transfer("ACME CORP", 600, AT).signedCents());
    }

    @Test
    void transferRejectsNonPositiveAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new Transfer("ACME CORP", 0, AT));
        assertThrows(IllegalArgumentException.class, () -> new Transfer("ACME CORP", -100, AT));
    }

    @Test
    void transferRejectsBlankCounterparty() {
        assertThrows(IllegalArgumentException.class, () -> new Transfer("  ", 100, AT));
    }

    @Test
    void convenienceTransferNormalizesCounterpartyBeforeDelegating() {
        assertEquals("ACME CORP", new Transfer("  acme corp ", 100).counterparty());
    }

    @Test
    void withdrawalFactoryRejectsNonPositiveAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new Withdrawal(0));
    }
}
