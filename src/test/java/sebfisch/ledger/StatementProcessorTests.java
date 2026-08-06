package sebfisch.ledger;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

class StatementProcessorTests {

    @Test
    void parsesDepositLines() {
        assertEquals(
                Optional.of(new Deposit(1500, Instant.parse("2025-01-03T10:15:30Z"))),
                StatementProcessor.parse("2025-01-03T10:15:30Z,deposit,1500"));
    }

    @Test
    void parsesTransferLinesWithCounterparty() {
        assertEquals(
                Optional.of(new Transfer("Acme Corp", 800, Instant.parse("2025-01-04T09:00:00Z"))),
                StatementProcessor.parse("2025-01-04T09:00:00Z,transfer,800,Acme Corp"));
    }

    @Test
    void malformedLinesParseToEmpty() {
        assertEquals(Optional.empty(), StatementProcessor.parse("not,a,transaction"));
        assertEquals(Optional.empty(), StatementProcessor.parse("2025-01-03T10:15:30Z,deposit"));
        assertEquals(Optional.empty(), StatementProcessor.parse("2025-01-03T10:15:30Z,teleport,999"));
        assertEquals(Optional.empty(), StatementProcessor.parse("2025-01-04T09:00:00Z,transfer,800"));
        assertEquals(Optional.empty(), StatementProcessor.parse("2025-01-04T09:00:00Z,transfer,-800,Acme"));
    }

    @Test
    void strictParsingReportsTheOffendingLine() {
        final MalformedLine error = assertThrows(
                MalformedLine.class,
                () -> StatementProcessor.parseStrict("garbage"));
        assertTrue(error.getMessage().contains("garbage"));
    }

    @Test
    void strictParsingTruncatesLongLinesInErrorMessages() {
        final String line = "x".repeat(100);
        final MalformedLine error = assertThrows(
                MalformedLine.class,
                () -> StatementProcessor.parseStrict(line));
        assertTrue(error.getMessage().length() < line.length());
    }

    @Test
    void statementSkipsMalformedLinesAndTracksTheBalance() {
        final List<String> log = List.of(
                "2025-01-03T10:15:30Z,deposit,1500",
                "this line is corrupt",
                "2025-01-04T09:00:00Z,transfer,800,Acme Corp",
                "2025-01-05T12:00:00Z,withdrawal,900");
        assertEquals(
                List.of(
                        "2025-01-03 deposit of 15.00 (balance 15.00)",
                        "2025-01-04 transfer of 8.00 to Acme Corp (balance 7.00)",
                        "2025-01-05 withdrawal of 9.00 (balance -2.00)"),
                StatementProcessor.statement(log.stream()));
    }

    @Test
    void formatsNegativeCentAmountsWithLeadingZero() {
        assertEquals("-0.05", StatementProcessor.euros(-5));
        assertEquals("0.05", StatementProcessor.euros(5));
        assertEquals("-12.34", StatementProcessor.euros(-1234));
    }

    @Test
    void emptyLogYieldsEmptyStatement() {
        assertEquals(List.of(), StatementProcessor.statement(Stream.of()));
    }

    @Test
    void negativeDepositsAreMalformed() {
        assertEquals(Optional.empty(),
                StatementProcessor.parse("2025-01-03T10:15:30Z,deposit,-500"));
    }
}
