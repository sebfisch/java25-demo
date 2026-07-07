package sebfisch.ledger;

// JEP 511: one module import instead of a block of single-type imports
// for List, Optional, Instant, DateTimeFormatter, Stream, Gatherer, ...
import module java.base;

/**
 * Parses CSV transaction logs and renders account statements.
 *
 * Expected line format (timestamp, kind, amount in cents, optional counterparty):
 *
 * <pre>
 * 2025-01-03T10:15:30Z,deposit,1500
 * 2025-01-04T09:00:00Z,transfer,800,Acme Corp
 * </pre>
 *
 * The capstone of the course: construction is validated by the transaction
 * constructors (JEP 513), the running balance is a gatherer (JEP 485),
 * and classification uses pattern matching (JEP 456).
 */
public final class StatementProcessor {

    private StatementProcessor() {
    }

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    /** Parses one CSV line, or empty if the line is malformed. */
    public static Optional<Transaction> parse(String line) {
        try {
            return Optional.of(parseStrict(line));
        } catch (MalformedLine e) {
            return Optional.empty();
        }
    }

    /** Parses one CSV line, throwing {@link MalformedLine} on bad input. */
    public static Transaction parseStrict(String line) {
        final String[] fields = line.split(",");
        if (fields.length < 3) {
            throw new MalformedLine(line);
        }
        try {
            final Instant at = Instant.parse(fields[0].strip());
            final String kind = fields[1].strip();
            final long cents = Long.parseLong(fields[2].strip());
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

    /** One line of a rendered statement: a transaction and the balance after it. */
    public record Entry(Transaction transaction, long balance) {
    }

    /** Pairs each transaction with the balance after it — a gatherer defined in place. */
    public static Gatherer<Transaction, ?, Entry> balanced() {
        return Gatherer.ofSequential(
                () -> new long[1],
                Gatherer.Integrator.ofGreedy((balance, transaction, downstream) -> {
                    balance[0] += transaction.signedCents();
                    return downstream.push(new Entry(transaction, balance[0]));
                }));
    }

    /**
     * Classifies a transaction for display.
     *
     * This version names every record component,
     * even those it never uses — task T2.1 cleans this up.
     */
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
                .map(StatementProcessor::parse)
                .flatMap(Optional::stream)
                .gather(balanced())
                .map(StatementProcessor::format)
                .toList();
    }

    /** Formats cents as a decimal amount, e.g. {@code -1234 -> "-12.34"}. */
    static String euros(long cents) {
        final long abs = Math.abs(cents);
        return "%s%d.%02d".formatted(cents < 0 ? "-" : "", abs / 100, abs % 100);
    }
}
