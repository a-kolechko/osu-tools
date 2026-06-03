package com.osudev.osutools.popularmaps.local;

import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.OsuFileData;
import com.osudev.osutools.popularmaps.local.BeatmapAnalysis.StreamResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BeatmapAnalysisTest {

    // 6 circles, 75ms apart (= 1/4 at 200 BPM, beatLength 300), tightly spaced => one 6-note stream.
    private static final String OSU = """
            [Difficulty]
            CircleSize:4
            ApproachRate:9
            [TimingPoints]
            0,300,4,2,0,100,1,0
            [HitObjects]
            100,100,0,1,0
            105,100,75,1,0
            110,100,150,1,0
            115,100,225,1,0
            120,100,300,1,0
            125,100,375,1,0
            """;

    @Test
    void parsesAndDetectsStream(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("test.osu");
        Files.writeString(file, OSU);

        OsuFileData data = BeatmapAnalysis.parseOsuFile(file);
        assertThat(data.cs()).isEqualTo(4.0);
        assertThat(data.ar()).isEqualTo(9.0);
        assertThat(data.timingPoints()).hasSize(1);
        assertThat(data.hitObjects()).hasSize(6);

        StreamResult sr = BeatmapAnalysis.analyzeStreams(data.timingPoints(), data.hitObjects(), data.cs());
        assertThat(sr.totalCircles()).isEqualTo(6);
        assertThat(sr.streamCircles()).isEqualTo(6);
        assertThat(sr.streamCount()).isEqualTo(1);
        assertThat(sr.longestStream()).isEqualTo(6);
        assertThat(sr.ratio()).isEqualTo(1.0);

        assertThat(BeatmapAnalysis.computeMainBpm(data.timingPoints(), data.hitObjects())).isEqualTo(200.0);
    }

    @Test
    void noStreamWhenSpacedOut(@TempDir Path dir) throws IOException {
        // Notes 600ms apart (= 1/2 at 200 BPM) -> not a 1/4 stream.
        Path file = dir.resolve("t2.osu");
        Files.writeString(file, """
                [TimingPoints]
                0,300,4,2,0,100,1,0
                [HitObjects]
                100,100,0,1,0
                100,100,600,1,0
                100,100,1200,1,0
                100,100,1800,1,0
                100,100,2400,1,0
                100,100,3000,1,0
                """);
        OsuFileData data = BeatmapAnalysis.parseOsuFile(file);
        StreamResult sr = BeatmapAnalysis.analyzeStreams(data.timingPoints(), data.hitObjects(), data.cs());
        assertThat(sr.streamCount()).isZero();
        assertThat(sr.ratio()).isZero();
    }
}
