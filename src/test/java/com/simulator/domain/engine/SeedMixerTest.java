package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SeedMixerTest {

  @Test
  void chains_the_parts_in_order() {
    assertThat(SeedMixer.combine(42, 7)).isEqualTo(SeedMixer.combine(SeedMixer.combine(42) + 7));
  }

  @Test
  void order_matters() {
    assertThat(SeedMixer.combine(1, 2)).isNotEqualTo(SeedMixer.combine(2, 1));
  }

  @Test
  void neighbouring_parts_do_not_collide() {
    Set<Long> seeds = new HashSet<>();
    for (long seed = 0; seed < 100; seed++) {
      for (long part = 0; part < 100; part++) {
        seeds.add(SeedMixer.combine(seed, part));
      }
    }

    assertThat(seeds).hasSize(10_000);
  }

  @Test
  void is_a_pure_function() {
    assertThat(SeedMixer.combine(42, 7, 3)).isEqualTo(SeedMixer.combine(42, 7, 3));
  }
}
