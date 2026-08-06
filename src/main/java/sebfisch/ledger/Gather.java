package sebfisch.ledger;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Gatherer;
import java.util.stream.Gatherer.Integrator;
import java.util.stream.Stream;

/**
 * Custom intermediate stream operations (JEP 485) for ledger pipelines.
 *
 * Each gatherer is a reusable pipeline stage in the spirit of Unix pipes:
 * it does not know or care which stream it will be plugged into.
 */
public final class Gather {

    private Gather() {
    }

    /** Emits the account balance after each transaction, starting from zero. */
    public static Gatherer<Transaction, ?, Long> runningBalance() {
        return Gatherer.ofSequential(
                () -> new long[1],
                Integrator.ofGreedy((balance, transaction, downstream) -> {
                    balance[0] += transaction.signedCents();
                    return downstream.push(balance[0]);
                }));
    }

    /** Emits only the transactions that push the balance from non-negative to negative. */
    public static Gatherer<Transaction, ?, Transaction> overdrafts() {
        return Gatherer.ofSequential(
                () -> new long[1],
                Integrator.ofGreedy((balance, transaction, downstream) -> {
                    final long before = balance[0];
                    balance[0] += transaction.signedCents();
                    if (before >= 0 && balance[0] < 0) {
                        return downstream.push(transaction);
                    }
                    return true;
                }));
    }

    /** Collapses each run of adjacent equal elements into its first element. */
    public static <T> Gatherer<T, ?, T> distinctUntilChanged() {
        return Gatherer.ofSequential(
                () -> new Previous<T>(),
                Integrator.ofGreedy((previous, element, downstream) -> {
                    if (previous.present && Objects.equals(previous.value, element)) {
                        return true;
                    }
                    previous.value = element;
                    previous.present = true;
                    return downstream.push(element);
                }));
    }

    private static final class Previous<T> {
        T value;
        boolean present;
    }

    /**
     * {@code Stream.map} re-implemented as a gatherer: stateless, one in, one out.
     * Together with {@link #filtering} it shows that gather subsumes
     * combining forms from the java-fun course.
     */
    public static <T, R> Gatherer<T, ?, R> mapping(Function<? super T, ? extends R> function) {
        return Gatherer.of(Integrator.ofGreedy((_, element, downstream) ->
                downstream.push(function.apply(element))));
    }

    /** {@code Stream.filter} re-implemented as a gatherer: stateless, one in, zero or one out. */
    public static <T> Gatherer<T, ?, T> filtering(Predicate<? super T> predicate) {
        return Gatherer.of(Integrator.ofGreedy((_, element, downstream) ->
                !predicate.test(element) || downstream.push(element)));
    }

    public static <T, R> Gatherer<T, ?, R> flatMapping(Function<? super T, ? extends Stream<? extends R>> mapper) {
        return Gatherer.of((_, element, downstream) -> {
            Stream<? extends R> results = mapper.apply(element);
            if (results == null) return true; // flatMap treats null as empty
            try (results) { // close results after consumtion or rejection
                return results //
                    .sequential() // ensure downstream push in encounter order
                    .allMatch(downstream::push); // allMatch aborts when downstream rejects
            }
        });
    }
    
    public static <T> Gatherer<T, ?, T> limiting(long maxSize) {
        return Gatherer.ofSequential(
            () -> new long[1],
            Integrator.of((count, element, downstream) -> {
                if (count[0] >= maxSize) {
                    return false;
                }
                count[0]++;
                return downstream.push(element) && count[0] < maxSize;
            }));
    }

    public static <T> Gatherer<T, ?, List<T>> windowWhile(Predicate<? super T> predicate) {
        return Gatherer.<T, ArrayList<T>, List<T>>ofSequential(
                ArrayList::new,
                Integrator.ofGreedy((window, element, downstream) -> {
                    if (predicate.test(element)) {
                        window.add(element);
                        return true;
                    }
                    if (window.isEmpty()) {
                        return true;
                    }
                    final List<T> emitted = List.copyOf(window);
                    window.clear();
                    return downstream.push(emitted);
                }),
                (window, downstream) -> {
                    if (!window.isEmpty()) {
                        downstream.push(List.copyOf(window));
                    }
                });
    }

    public record MonthlyStatement(YearMonth month, long closingBalance) {}

    public static Gatherer<Transaction, ?, MonthlyStatement> monthlyStatements() {
        final class State {
            YearMonth month;
            long balance;
        }
        return Gatherer.ofSequential(
            State::new,
            Integrator.ofGreedy((state, transaction, downstream) -> {
                final YearMonth month =
                        YearMonth.from(transaction.at().atZone(ZoneOffset.UTC));
                boolean wantsMore = true;
                if (state.month != null && !month.equals(state.month)) {
                    wantsMore = downstream.push(
                            new MonthlyStatement(state.month, state.balance));
                }
                state.month = month;
                state.balance += transaction.signedCents();
                return wantsMore;
            }),
            (state, downstream) -> {
                if (state.month != null) {
                    downstream.push(new MonthlyStatement(state.month, state.balance));
                }
            });
    }
    
    public static Gatherer<Transaction, ?, Long> largestAmount() {
        return Gatherer.of(
                () -> new long[1],
                Integrator.ofGreedy((max, transaction, _) -> {
                    max[0] = Math.max(max[0], Math.abs(transaction.cents()));
                    return true;
                }),
                (left, right) -> {
                    left[0] = Math.max(left[0], right[0]);
                    return left;
                },
                (max, downstream) -> downstream.push(max[0]));
    }
}
