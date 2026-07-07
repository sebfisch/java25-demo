package sebfisch.ledger;

import java.io.Serial;

/**
 * Thrown by {@link StatementProcessor#parseStrict} for lines that cannot be parsed.
 *
 * The constructor prepares its message in a local variable
 * before the {@code super(...)} call — a statement in this position
 * is legal since JEP 513 (Flexible Constructor Bodies).
 */
public class MalformedLine extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    static final int PREVIEW_LENGTH = 40;

    public MalformedLine(String line) {
        final String preview = line.length() > PREVIEW_LENGTH
                ? line.substring(0, PREVIEW_LENGTH) + "…"
                : line;
        super("cannot parse line: " + preview);
    }
}
