package sebfisch;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Gatherer;
import java.util.stream.Gatherer.Integrator;

public class Demo {
    sealed interface Transaction permits Deposit, Withdrawal, Transfer {
        long cents();
        Instant at();


        default long signedCents() {
            return switch (this) {
                case Deposit(long cents, _) -> cents;
                case Withdrawal(long cents, _) -> -cents;
                case Transfer(_, long cents, _) -> -cents;
            };
        }
    }

    record Deposit(long cents, Instant at) implements Transaction {}
    record Withdrawal(long cents, Instant at) implements Transaction {}
    record Transfer(String counterparty, long cents, Instant at) implements Transaction {}

    void main() {
        List<Transaction> transactions = List.of(
            new Deposit(1500L, Instant.now()),
            new Withdrawal(300L, Instant.now()),
            new Transfer("SuB", 800L, Instant.now()),
            new Deposit(2000L, Instant.now())
        );

        // long[] balance = { 0 };
        // List<Long> balances = transactions.stream()
        //     .map(tx -> {
        //         balance[0] += tx.signedCents();
        //         return balance[0];
        //     })
        //     .toList();
        // IO.println(balances);

        // List<Long> balances = transactions.stream().collect(
        //     // () -> new ArrayList()
        //     ArrayList::new,
        //     (list, tx) -> list.add(
        //         (list.isEmpty() ? 0 : list.getLast()) + tx.signedCents()
        //     ),
        //     (left, right) -> { throw new UnsupportedOperationException(); }
        // );
        // IO.println(balances);

        List<Long> balances = transactions.stream().gather(runningBalance()).toList();
        IO.println(balances);
    }

    static Gatherer<Transaction, ?, Long> runningBalance() {
        return Gatherer.ofSequential(
            () -> new long[] { 0 }, // initializer
            Integrator.ofGreedy((balance, transaction, downstream) -> {
                balance[0] += transaction.signedCents();
                return downstream.push(balance[0]); // integrator
            })
        );
    }
}
