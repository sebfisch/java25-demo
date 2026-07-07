package sebfisch.readings;

import java.time.Instant;

/**
 * A sensor event: seed for the capstone task.
 *
 * Point the statement-processor pipeline at this second event stream:
 * parse CSV lines, smooth samples with a moving average,
 * and detect threshold crossings with a custom gatherer.
 */
public sealed interface Reading permits Sample, Outage {

    Instant at();
}
