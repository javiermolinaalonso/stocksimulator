package com.simulator.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.model.SimulationResult;
import com.simulator.support.TestSimulations;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InMemorySimulationRepositoryTest {

  private static final UUID SECOND_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

  private final InMemorySimulationRepository repository = new InMemorySimulationRepository();

  @Test
  void saves_and_finds_a_result() {
    SimulationResult result =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 1));

    repository.save(result);

    assertThat(repository.findById(TestSimulations.ID)).containsSame(result);
  }

  @Test
  void returns_empty_for_unknown_id() {
    assertThat(repository.findById(UUID.fromString("00000000-0000-0000-0000-000000000099")))
        .isEmpty();
  }

  @Test
  void returns_no_results_initially() {
    assertThat(repository.findAll()).isEmpty();
  }

  @Test
  void finds_all_in_insertion_order() {
    SimulationResult first =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 1));
    SimulationResult second =
        TestSimulations.engine().simulate(SECOND_ID, TestSimulations.config(1, 1));

    repository.save(first);
    repository.save(second);

    assertThat(repository.findAll()).containsExactly(first, second);
  }

  // Caracterización: reimportar un ticker real reutiliza su id y depende de que save lo sustituya
  // sin moverlo, para que conserve su sitio en la watchlist.
  @Test
  void save_with_an_existing_id_replaces_it_in_place() {
    SimulationResult first =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 1));
    SimulationResult second =
        TestSimulations.engine().simulate(SECOND_ID, TestSimulations.config(1, 1));
    SimulationResult replacement =
        TestSimulations.engine().simulate(TestSimulations.ID, TestSimulations.config(1, 2));

    repository.save(first);
    repository.save(second);
    repository.save(replacement);

    assertThat(repository.findAll()).containsExactly(replacement, second);
    assertThat(repository.findById(TestSimulations.ID)).containsSame(replacement);
  }
}
