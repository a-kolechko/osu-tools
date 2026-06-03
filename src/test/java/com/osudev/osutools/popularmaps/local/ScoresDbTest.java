package com.osudev.osutools.popularmaps.local;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ScoresDbTest {

    @Test
    void modsToString() {
        assertThat(ScoresDb.modsToString(0)).isEqualTo("NM");
        assertThat(ScoresDb.modsToString(1 << 3)).isEqualTo("HD");
        assertThat(ScoresDb.modsToString((1 << 3) | (1 << 6))).isEqualTo("HDDT"); // HD + DT, in order
        assertThat(ScoresDb.modsToString((1 << 4) | (1 << 3))).isEqualTo("HDHR"); // HD before HR by order
        assertThat(ScoresDb.modsToString((1 << 6) | (1 << 9))).isEqualTo("DTNC"); // DT + NC bits
    }
}
