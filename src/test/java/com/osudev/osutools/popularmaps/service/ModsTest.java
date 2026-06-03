package com.osudev.osutools.popularmaps.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ModsTest {

    @Test
    void keyNormalizesNcToDtAndDropsIgnored() {
        assertThat(Mods.key(List.of("HD", "DT"))).isEqualTo("DT"); // HD ignored
        assertThat(Mods.key(List.of("NC"))).isEqualTo("DT");       // NC -> DT
        assertThat(Mods.key(List.of())).isEqualTo("NM");
        assertThat(Mods.key(List.of("SD", "PF", "SO", "NF"))).isEqualTo("NM"); // all ignored
    }

    @Test
    void keyIsSortedAndDeduped() {
        assertThat(Mods.key(List.of("HR", "DT", "HD"))).isEqualTo("DT+HR");
        assertThat(Mods.key(List.of("DT", "HR"))).isEqualTo("DT+HR");
        assertThat(Mods.key(List.of("NC", "DT"))).isEqualTo("DT"); // NC->DT dedupes with DT
    }

    @Test
    void modAdjustments() {
        assertThat(Mods.applyBpm(180, "DT")).isEqualTo(270.0);
        assertThat(Mods.applyBpm(180, "HT")).isEqualTo(135.0);
        assertThat(Mods.applyBpm(180, "NM")).isEqualTo(180.0);

        assertThat(Mods.applyCs(4.0, "HR")).isEqualTo(5.2);
        assertThat(Mods.applyCs(4.0, "EZ")).isEqualTo(2.0);
        assertThat(Mods.applyCs(9.0, "HR")).isEqualTo(10.0); // capped

        assertThat(Mods.applyAr(9.0, "NM")).isEqualTo(9.0);
        assertThat(Mods.applyAr(9.0, "HR")).isEqualTo(10.0); // 12.6 capped to 10
        assertThat(Mods.applyAr(9.0, "DT")).isCloseTo(10.33, org.assertj.core.data.Offset.offset(0.01));
    }
}
