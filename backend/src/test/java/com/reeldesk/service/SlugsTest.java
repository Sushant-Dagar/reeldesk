package com.reeldesk.service;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SlugsTest {

    @Test
    void slugifyStripsAccentsAndPunctuation() {
        assertThat(Slugs.slugify("  Amélie: Le Fabuleux Destin!  ")).isEqualTo("amelie-le-fabuleux-destin");
        assertThat(Slugs.slugify("???")).isEqualTo("untitled");
    }

    @Test
    void uniqueAppendsCounterWhenTaken() {
        Set<String> taken = Set.of("sacred-games", "sacred-games-2");
        assertThat(Slugs.unique("Sacred Games", taken::contains)).isEqualTo("sacred-games-3");
    }
}
