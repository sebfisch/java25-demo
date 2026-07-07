package sebfisch.readings;

import java.time.Instant;

/** A temperature measurement in tenths of a degree Celsius (exact, like cents). */
public record Sample(int deciCelsius, Instant at) implements Reading {
}
