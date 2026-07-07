package sebfisch.ledger;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Gatherer;
import java.util.stream.Gatherer.Integrator;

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
}
