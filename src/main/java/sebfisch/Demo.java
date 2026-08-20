package sebfisch;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Gatherer;
import java.util.stream.Gatherer.Integrator;
import java.util.stream.Stream;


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

    record Withdrawal(long cents, Instant at) implements Transaction {
        static Withdrawal of(long cents) {
            if (cents <= 0) {
                throw new IllegalArgumentException("amount must be positive: " + cents);
            }
            return new Withdrawal(cents, Instant.now());
        };
    }

    record Transfer(String counterparty, long cents, Instant at) implements Transaction {
        public Transfer {
            if (cents <= 0) {
                throw new IllegalArgumentException("amount must be positive: " + cents);
            }
            if(counterparty.isBlank()) {
                throw new IllegalArgumentException("counterparty must not be blank");
            }
        }
        public Transfer(String counterparty, long cents) {
            String normalized = counterparty.strip().toUpperCase(Locale.ROOT);
            this(normalized, cents, Instant.now());
        }
    }

    void main() {
        Deposit first = new Deposit(1500L, Instant.now());
        List<Transaction> transactions = List.of(
            first,
            first,
            first,
            new Withdrawal(3000L, Instant.now()),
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

        // List<Long> balances = transactions.stream().gather(runningBalance()).toList();
        // IO.println(balances);

        // transactions.stream().gather(overdrafts()).forEach(IO::println);

        transactions.stream().gather(distinctUntilChanged()).forEach(IO::println);

        long count = 0L;
        for (var _ : transactions) {
            count++;
        }
        IO.println(count);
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

    static Gatherer<Transaction, ?, Transaction> overdrafts() {
        return Gatherer.ofSequential(
            () -> new long[] { 0 }, // initializer
            Integrator.ofGreedy((balance, transaction, downstream) -> {
                long before = balance[0];
                balance[0] += transaction.signedCents();
                if (before >= 0 && balance[0] < 0) {
                    return downstream.push(transaction);
                }
                return true;
            })
        );
    }

    static <T> Gatherer<T, ? , T> distinctUntilChanged() {
        final class Previous {
            T value;
            boolean present;
        }        
        return Gatherer.ofSequential(
            Previous::new,
            Integrator.ofGreedy((previous, value, downstream) -> {
                if (previous.present && Objects.equals(value, previous.value)) {
                    return true;
                }
                previous.present = true;
                previous.value = value;
                return downstream.push(value);
            })
        );
    }

    // 2025-01-03T10:15:30Z,deposit,1500
    // this line is corrupt
    // 2025-01-04T09:00:00Z,transfer,800,Acme Corp
    // 2025-01-05T12:00:00Z,withdrawal,900

    static class MalformedLine extends RuntimeException {
        static final int PREVIEW_LENGTH = 40;
        public MalformedLine(String line) {
            final String preview = line.length() > PREVIEW_LENGTH
                ? line.substring(0, PREVIEW_LENGTH) + "…"
                : line;
            super("cannot parse line: " + preview);
        }
    }

    static Optional<Transaction> parse(String line) {
        try {
            return Optional.of(parseStrict(line));
        } catch(MalformedLine e) {
            return Optional.empty();
        }
    }

    static Transaction parseStrict(String line) {
        final String[] fields = line.split(",");
        if (fields.length < 3) {
            throw new MalformedLine(line);
        }
        try {
            Instant at = Instant.parse(fields[0].strip());
            String kind = fields[1].strip();
            long cents = Long.parseLong(fields[2].strip());
            return switch (kind) {
                case "deposit" -> new Deposit(cents, at);
                case "withdrawal" -> new Withdrawal(cents, at);
                case "transfer" -> new Transfer(fields[3].strip(), cents, at);
                default -> throw new MalformedLine(line);
            };
        } catch (DateTimeParseException e) {
            throw new MalformedLine(line);
        } catch (NumberFormatException e) {
            throw new MalformedLine(line);
        } catch (IllegalArgumentException e) {
            throw new MalformedLine(line);
        } catch (ArrayIndexOutOfBoundsException e) {
            throw new MalformedLine(line);
        }
    }

    record Entry(Transaction transaction, long balance) {}

    static Gatherer<Transaction, ?, Entry> balanced() {
        return Gatherer.ofSequential(
            () -> new long[] { 0 },
            Integrator.ofGreedy((currentBalance, transaction, downstream) -> {
                currentBalance[0] += transaction.signedCents();
                return downstream.push(new Entry(transaction, currentBalance[0]));
            })
        );
    }

    // 2025-01-03 deposit of 15.00 (balance 15.00)
    // 2025-01-04 transfer of 8.00 to Acme Corp (balance 7.00)
    // 2025-01-05 withdrawal of 9.00 (balance -2.00)
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    @SuppressWarnings("unused")
    public static String describe(Transaction transaction) {
        return switch (transaction) {
            case Deposit(long cents, Instant at) ->
                "deposit of " + euros(cents);
            case Withdrawal(long cents, Instant at) ->
                "withdrawal of " + euros(cents);
            case Transfer(String counterparty, long cents, Instant at) ->
                "transfer of " + euros(cents) + " to " + counterparty;
        };
    }

    /** Formats one statement entry, e.g. {@code "2025-01-03 deposit of 15.00 (balance 15.00)"}. */
    public static String format(Entry entry) {
        return "%s %s (balance %s)".formatted(
                DATE.format(entry.transaction().at()),
                describe(entry.transaction()),
                euros(entry.balance()));
    }

    /** Renders a statement: parses lines, skips malformed ones, adds running balances. */
    public static List<String> statement(Stream<String> lines) {
        return lines
                .map(Demo::parse)
                .flatMap(Optional::stream)
                .gather(balanced())
                .map(Demo::format)
                .toList();
    }

    /** Formats cents as a decimal amount, e.g. {@code -1234 -> "-12.34"}. */
    static String euros(long cents) {
        final long abs = Math.abs(cents);
        return "%s%d.%02d".formatted(cents < 0 ? "-" : "", abs / 100, abs % 100);
    }
}
