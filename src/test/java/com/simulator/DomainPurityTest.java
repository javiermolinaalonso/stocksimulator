package com.simulator;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DomainPurityTest {

  private static final Path DOMAIN_SRC = Path.of("src/main/java/com/simulator/domain");

  private static final List<String> FORBIDDEN_TOKENS =
      List.of(
          "Math.random(",
          "new Random(",
          "ThreadLocalRandom",
          "Instant.now(",
          "LocalDate.now(",
          "LocalDateTime.now(",
          "System.currentTimeMillis(",
          "System.nanoTime(");

  @Test
  void domain_does_not_use_ambient_randomness_or_time() throws IOException {
    if (!Files.exists(DOMAIN_SRC)) {
      return;
    }

    try (Stream<Path> files = Files.walk(DOMAIN_SRC)) {
      List<String> violations =
          files
              .filter(path -> path.toString().endsWith(".java"))
              .flatMap(DomainPurityTest::violationsIn)
              .toList();

      assertThat(violations)
          .as(
              "domain/ debe recibir semilla y fechas por parámetro; "
                  + "usa RandomProvider y Clock en lugar de APIs globales")
          .isEmpty();
    }
  }

  private static Stream<String> violationsIn(Path file) {
    try {
      return Files.readAllLines(file).stream()
          .filter(line -> !line.trim().startsWith("//"))
          .flatMap(line ->
              FORBIDDEN_TOKENS.stream()
                  .filter(line::contains)
                  .map(token -> "%s contiene '%s'".formatted(file, token)));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
