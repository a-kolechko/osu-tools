package com.osudev.osutools.popularmaps.diff;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class OsuDifficultyTest {

    private static final String OSU = """
            osu file format v14

            [General]
            Mode: 0
            StackLeniency: 0.7

            [Difficulty]
            HPDrainRate:5
            CircleSize:4
            OverallDifficulty:8
            ApproachRate:9
            SliderMultiplier:1.6
            SliderTickRate:1

            [TimingPoints]
            0,300,4,2,0,100,1,0

            [HitObjects]
            100,100,0,1,0
            200,150,150,1,0
            300,100,300,2,0,B|350:200|256:300,1,180
            120,200,900,1,0
            256,192,1050,1,0
            400,120,1200,1,0
            """;

    @Test
    void computesPositiveFiniteStarAndPp(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("m.osu");
        Files.writeString(file, OSU);

        OsuDifficulty.Result r = OsuDifficulty.compute(file, 0); // NM
        assertThat(r.star()).isFinite().isGreaterThan(0);
        assertThat(r.pp()).isFinite().isGreaterThan(0);
        assertThat(r.cs()).isEqualTo(4.0);
        assertThat(r.ar()).isEqualTo(9.0);
        assertThat(r.bpm()).isEqualTo(200.0); // 300ms beat length

        // DT should raise star rating vs NM.
        OsuDifficulty.Result dt = OsuDifficulty.compute(file, DiffMods.DT);
        assertThat(dt.star()).isGreaterThan(r.star());
    }

    @Test
    void modsToBits() {
        assertThat(OsuDifficulty.modsToBits("NM")).isZero();
        assertThat(OsuDifficulty.modsToBits("HDDT")).isEqualTo(DiffMods.HD | DiffMods.DT);
        assertThat(OsuDifficulty.modsToBits("NC")).isEqualTo((1 << 6) | (1 << 9));
    }
}
