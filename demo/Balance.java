// A complete Java program in a compact source file (JEP 512).
// Run it directly, without any build step:
//
//     java demo/Balance.java
//
// Compact source files implicitly import the java.base module (JEP 511),
// so List, Gatherers, and Stream need no import declarations at all.
// IO lives in java.lang since JDK 25.

void main() {
    var movements = List.of(1500L, -300L, -800L, 2000L);
    var balances = movements.stream()
            .gather(Gatherers.scan(() -> 0L, Long::sum))
            .toList();
    IO.println("movements: " + movements);
    IO.println("balances:  " + balances);
}
