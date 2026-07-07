package sebfisch.readings;

import java.time.Instant;

/** A gap in the sensor feed, reported when the sensor comes back. */
public record Outage(Instant at) implements Reading {
}
