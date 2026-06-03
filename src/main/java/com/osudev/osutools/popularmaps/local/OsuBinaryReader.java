package com.osudev.osutools.popularmaps.local;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Little-endian cursor reader for osu!'s legacy binary database files
 * (osu!.db / scores.db).
 * Java has no unsigned types, so unsigned 8/16/32-bit reads widen into the next
 * signed type.
 *
 * @see <a href="https://github.com/ppy/osu/wiki/Legacy-database-file-structure">format</a>
 */
public final class OsuBinaryReader {

    private final ByteBuffer buf;

    public OsuBinaryReader(byte[] data) {
        this.buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
    }

    public int position() {
        return buf.position();
    }

    public int readU8() {
        return buf.get() & 0xFF;
    }

    public int readU16() {
        return buf.getShort() & 0xFFFF;
    }

    public short readI16() {
        return buf.getShort();
    }

    public int readI32() {
        return buf.getInt();
    }

    public long readU32() {
        return buf.getInt() & 0xFFFFFFFFL;
    }

    public long readI64() {
        return buf.getLong();
    }

    public long readU64() {
        return buf.getLong();
    }

    public boolean readBool() {
        return readU8() != 0;
    }

    public float readF32() {
        return buf.getFloat();
    }

    public double readF64() {
        return buf.getDouble();
    }

    public void skip(int n) {
        buf.position(buf.position() + n);
    }

    /** Reads a 4-byte length-prefixed byte array, discarding its contents. */
    public void readByteArray() {
        int len = readI32();
        if (len > 0) {
            skip(len);
        }
    }

    public long readUleb128() {
        long result = 0;
        int shift = 0;
        while (true) {
            int b = readU8();
            result |= ((long) (b & 0x7f)) << shift;
            if ((b & 0x80) == 0) {
                break;
            }
            shift += 7;
        }
        return result;
    }

    /** osu! string: 0x00 = empty, 0x0b = ULEB128 length then UTF-8 bytes. */
    public String readString() {
        int indicator = readU8();
        if (indicator == 0x0b) {
            int len = (int) readUleb128();
            byte[] bytes = new byte[len];
            buf.get(bytes);
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return "";
    }
}
