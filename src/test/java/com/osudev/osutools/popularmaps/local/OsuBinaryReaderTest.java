package com.osudev.osutools.popularmaps.local;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OsuBinaryReaderTest {

    @Test
    void readsLittleEndianPrimitivesStringAndUleb() {
        byte[] data = {
                1, 0, 0, 0,                                  // u32 = 1
                0x0b, 0x02, 0x68, 0x69,                      // string "hi"
                (byte) 0xAC, 0x02,                           // uleb128 = 300
                0, 0, 0, 0, 0, 0, (byte) 0xF8, 0x3F          // f64 = 1.5
        };
        OsuBinaryReader r = new OsuBinaryReader(data);
        assertThat(r.readU32()).isEqualTo(1L);
        assertThat(r.readString()).isEqualTo("hi");
        assertThat(r.readUleb128()).isEqualTo(300L);
        assertThat(r.readF64()).isEqualTo(1.5);
    }

    @Test
    void emptyStringIndicator() {
        OsuBinaryReader r = new OsuBinaryReader(new byte[]{0x00, 0x07});
        assertThat(r.readString()).isEmpty();
        assertThat(r.readU8()).isEqualTo(7);
    }
}
