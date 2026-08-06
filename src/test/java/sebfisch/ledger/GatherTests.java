package sebfisch.ledger;

import java.time.Instant;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class GatherTests {

    private static final Instant AT = Instant.parse("2025-01-03T10:00:00Z");

    private static final List<Transaction> HISTORY = List.of(
            new Deposit(1500, AT),
            new Withdrawal(300, AT),
            new Withdrawal(800, AT),
            new Transfer("ACME CORP", 600, AT), // balance dips below zero here
            new Deposit(2000, AT));

    @Test
    void runningBalanceEmitsOneBalancePerTransaction() {
        assertEquals(
                List.of(1500L, 1200L, 400L, -200L, 1800L),
                HISTORY.stream().gather(Gather.runningBalance()).toList());
    }

    @Test
    void overdraftsEmitsOnlyTransactionsCrossingBelowZero() {
        assertEquals(
                List.of(new Transfer("ACME CORP", 600, AT)),
                HISTORY.stream().gather(Gather.overdrafts()).toList());
    }

    @Test
    void overdraftsIgnoresTransactionsWhileAlreadyOverdrawn() {
        final List<Transaction> history = List.of(
                new Withdrawal(100, AT), // crosses below zero
                new Withdrawal(200, AT), // already below zero
                new Deposit(1000, AT),
                new Withdrawal(800, AT)); // crosses again
        assertEquals(
                List.of(new Withdrawal(100, AT), new Withdrawal(800, AT)),
                history.stream().gather(Gather.overdrafts()).toList());
    }

    @Test
    void distinctUntilChangedCollapsesAdjacentDuplicates() {
        assertEquals(
                List.of(1, 2, 1),
                Stream.of(1, 1, 2, 2, 2, 1).gather(Gather.distinctUntilChanged()).toList());
    }

    @Test
    void distinctUntilChangedKeepsNonAdjacentDuplicates() {
        final Withdrawal charge = new Withdrawal(999, AT);
        final List<Transaction> history =
                List.of(charge, charge, new Deposit(50, AT), charge);
        assertEquals(
                List.of(charge, new Deposit(50, AT), charge),
                history.stream().gather(Gather.distinctUntilChanged()).toList());
    }

    private static final Random RANDOM = new Random(25);

    static Stream<List<Long>> randomAmounts() {
        return Stream.generate(
                () -> RANDOM.longs(20, -5000, 5000).boxed().toList())
                .limit(100);
    }

    @ParameterizedTest
    @MethodSource("randomAmounts")
    void mappingGathererAgreesWithStreamMap(List<Long> amounts) {
        assertEquals(
                amounts.stream().map(cents -> cents * 2).toList(),
                amounts.stream().gather(Gather.mapping(cents -> cents * 2)).toList());
    }

    @ParameterizedTest
    @MethodSource("randomAmounts")
    void filteringGathererAgreesWithStreamFilter(List<Long> amounts) {
        assertEquals(
                amounts.stream().filter(cents -> cents > 0).toList(),
                amounts.stream().gather(Gather.filtering(cents -> cents > 0)).toList());
    }

    @ParameterizedTest
    @MethodSource("randomAmounts")
    void flatMappingGathererAgreesWithStreamFlatMap(List<Long> amounts) {
        Function<Long,Stream<Long>> mapper = cents -> cents > 0 ? Stream.of(cents, -cents) : Stream.of(cents);
        assertEquals(
                amounts.stream().flatMap(mapper).toList(),
                amounts.stream().gather(Gather.flatMapping(mapper)).toList());
    }
    @Test
    void isOutgoingReturnsFalseForDeposit() {
        assertFalse(new Deposit(100L).isOutgoing());
    }
}
