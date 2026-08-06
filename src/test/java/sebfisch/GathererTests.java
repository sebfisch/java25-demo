package sebfisch;

import java.util.List;
import java.util.Optional;
import java.util.stream.Gatherers;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import org.junit.jupiter.api.Test;

import sebfisch.ledger.StatementProcessor;

/**
 * Executable specification of the built-in gatherers (JEP 485)
 * on toy inputs, in the style of the java-fun course's StreamTests.
 *
 * Gatherers.mapConcurrent also exists but belongs to a concurrency course.
 */
class GathererTests {

    @Test
    void scanEmitsOneRunningValuePerElement() {
        assertEquals(
                List.of(1, 3, 6),
                Stream.of(1, 2, 3)
                        .gather(Gatherers.scan(() -> 0, Integer::sum))
                        .toList());
    }

    @Test
    void scanDoesNotEmitTheInitialValue() {
        assertEquals(
                List.of(),
                Stream.<Integer>of()
                        .gather(Gatherers.scan(() -> 0, Integer::sum))
                        .toList());
    }

    @Test
    void foldEmitsOnlyTheFinalValue() {
        assertEquals(
                List.of(6),
                Stream.of(1, 2, 3)
                        .gather(Gatherers.fold(() -> 0, Integer::sum))
                        .toList());
    }

    @Test
    void foldEmitsTheSeedForEmptyInput() {
        assertEquals(
                List.of(0),
                Stream.<Integer>of()
                        .gather(Gatherers.fold(() -> 0, Integer::sum))
                        .toList());
    }

    @Test
    void windowFixedBatchesElementsAndKeepsThePartialLastWindow() {
        assertEquals(
                List.of(List.of(1, 2), List.of(3, 4), List.of(5)),
                Stream.of(1, 2, 3, 4, 5)
                        .gather(Gatherers.windowFixed(2))
                        .toList());
    }

    @Test
    void windowSlidingEmitsOverlappingWindows() {
        assertEquals(
                List.of(List.of(1, 2, 3), List.of(2, 3, 4)),
                Stream.of(1, 2, 3, 4)
                        .gather(Gatherers.windowSliding(3))
                        .toList());
    }

    @Test
    void slidingWindowsYieldMovingAverages() {
        assertEquals(
                List.of(15.0, 25.0, 35.0),
                Stream.of(10, 20, 30, 40)
                        .gather(Gatherers.windowSliding(2))
                        .map(window -> window.stream()
                                .mapToInt(Integer::intValue)
                                .average()
                                .orElseThrow())
                        .toList());
    }

    @Test
    void gatherersComposeWithAndThen() {
        assertEquals(
                List.of(List.of(1, 3), List.of(6)),
                Stream.of(1, 2, 3)
                        .gather(Gatherers.scan(() -> 0, Integer::sum)
                                .andThen(Gatherers.windowFixed(2)))
                        .toList());
    }

    @Test
    void gatherersRespectDownstreamShortCircuiting() {
        assertEquals(
                List.of(1, 3),
                Stream.iterate(1, n -> n + 1) // infinite
                        .gather(Gatherers.scan(() -> 0, Integer::sum))
                        .limit(2)
                        .toList());
    }
}
