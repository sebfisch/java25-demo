package sebfisch;

import module java.base;
import java.util.stream.Gatherer.Integrator;

public class Demo {

    final static String INPUT =  //
        "2025-01-03T10:15:30Z,deposit,1500\n" + //
        "this line is corrupt\n" + //
        "2025-01-04T09:00:00Z,transfer,800,Acme Corp\n" + //
        "2025-01-05T12:00:00Z,withdrawal,900";

    public void main() {
        INPUT.lines() //
            .map(Demo::parse) //
            .flatMap(Optional::stream) //
            .gather(balanced()) //
            .map(Demo::format) //
            .forEach(IO::println);
    }

    static void example1() {
        Stream<Transaction> transactions = INPUT.lines() //
            .map(Demo::parse) //
            .flatMap(Optional::stream);
        Stream<Deposit> deposits = transactions.gather(elementsOfType(Deposit.class));
        IO.println(deposits);
    }

    static <T> Gatherer<Object, ?, T> elementsOfType(Class<T> cls) {
        return filtering(cls::isInstance).andThen(mapping(cls::cast));
    }

    public static void old_main(String[] args) {
        List<Transaction> transactions = List.of( //
            new Deposit(100L, Instant.now()),
            new Deposit(100L, Instant.now()) ,//
            new Withdrawal(200L, Instant.now()), //
            new Transfer("", 100L, Instant.now()), //
            new Deposit(500L, Instant.now()),
            new Withdrawal(200L, Instant.now()), //
            new Withdrawal(200L, Instant.now()), //
            new Withdrawal(200L, Instant.now()) //
        );

        int count = 0;
        for (var _ : transactions) {
            count++;
        }
        IO.println(count);

        List<Long> balances = transactions.stream() //
            .gather(runningBalance()) //
            .toList();
        IO.println(balances);
        List<Transaction> overdrafts = transactions.stream() //
            .gather(overdrafts()) //
            .toList();
        IO.println(overdrafts);
        List<Transaction> mapped = transactions.stream() //
            .parallel() // 
            .gather(mapping(t -> t)) //
            .map(t -> t) //
            .toList();
        IO.println(mapped);
    }

    static Gatherer<Transaction, ?, Long> runningBalance() {
        return Gatherer.ofSequential(() -> new long[]{ 0L }, //
            Gatherer.Integrator.ofGreedy((balance, transaction, downstream) -> {
                balance[0] += transaction.signedCents();
                return downstream.push(balance[0]);
            }) //
        );
    }


    static Gatherer<Transaction, ?, Transaction> overdrafts() {
        class MutableLong {
            long value;
        }
        return Gatherer.ofSequential(() -> new MutableLong(), //
            Gatherer.Integrator.ofGreedy((balance, transaction, downstream) -> {
                final long before = balance.value;
                balance.value += transaction.signedCents();
                if (before >= 0 && balance.value < 0) {
                    return downstream.push(transaction);
                }
                return true;
            }) //
        );
    }

    static <T, R> Gatherer<T, ?, R> mapping(Function<T,R> mapper) {
        return Gatherer.of( //
            Integrator.ofGreedy((_, element, downstream) -> downstream.push(mapper.apply(element))) //
        );
    }

    static <T> Gatherer<T, ?, T> filtering(Predicate<T> predicate) {
        return Gatherer.of( //
            Integrator.ofGreedy((_, element, downstream) -> {
                // !predicate.test(element) || downstream.push(element);
                if (predicate.test(element)) {
                    return downstream.push(element);
                }
                return true;
            }) //
        );
    }

    static Optional<Transaction> parse(String line) {
        try {
            return Optional.of(parseStrict(line));
        } catch(MalformedLine e) {
            return Optional.empty();
        }
    }

    /*
     * 2025-01-03T10:15:30Z,deposit,1500
     * 2025-01-04T09:00:00Z,transfer,800,Acme Corp 
     */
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

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    static String format(Entry entry) {
        return "%s %s (balance %s)".formatted( //
            DATE.format(entry.transaction().at()), //
            describe(entry.transaction()), //
            euros(entry.balance()) //
        );
    }

    static String describe(Transaction transaction) {
        return switch (transaction) {
            case Deposit(long cents, Instant at) -> "deposit of " + euros(cents);
            case Withdrawal(long cents, Instant at) -> "withdrawal of " + euros(cents);
            case Transfer(String counterparty, long cents, Instant at) ->
                "transfer of " + euros(cents) + " to " + counterparty;
        };
    }

    static String euros(long cents) {
        long abs = Math.abs(cents);
        return "%s%d.%02d".formatted(cents < 0 ? "-" : "", abs / 100, abs % 100);
    }

    static Gatherer<Transaction, ?, Entry> balanced() {
        return Gatherer.ofSequential(//
            () -> new long[]{ 0 }, //
            Integrator.ofGreedy((balance, transaction, downstream) -> {
                balance[0] += transaction.signedCents();
                return downstream.push(new Entry(transaction, balance[0]));
            }) //
        );
    }
}

record Entry(Transaction transaction, long balance) {}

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
    }
}

record Transfer(String counterparty, long cents, Instant at) implements Transaction {
    public Transfer {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + cents);
        }
        if (counterparty.isBlank()) {
            throw new IllegalArgumentException("counterparty must not be blank");
        }
        // init private fields here
    }

    public Transfer(String counterparty, long cents) {
        String normalized = counterparty.strip().toUpperCase();
        this(normalized, cents, Instant.now());
    }
}

class MalformedLine extends RuntimeException {
    static final int PREVIEW_LENGTH = 40;
    public MalformedLine(String line) {
        String preview = line.length() > PREVIEW_LENGTH 
            ? line.substring(0, PREVIEW_LENGTH) + "..." 
            : line;
        super("cannot parse line: " + preview);
    }
}