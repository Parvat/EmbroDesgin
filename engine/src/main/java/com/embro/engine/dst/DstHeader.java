package com.embro.engine.dst;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The 512-byte text header at the start of a DST file.
 * <p>
 * Fields are short lines such as {@code LA:name}, {@code ST:  12345}, {@code CO:  5},
 * separated by carriage returns. Values in the header are what the software that wrote the
 * file claims; check C2 compares them with the real stitches.
 *
 * @param label       design name (LA)
 * @param stitchCount claimed record count (ST), or -1 if missing or unreadable
 * @param colorCount  claimed colour changes (CO), or -1
 * @param plusX       claimed extent right of the start, 0.1 mm (+X), or -1
 * @param minusX      claimed extent left of the start, 0.1 mm (-X), or -1
 * @param plusY       claimed extent above the start, 0.1 mm (+Y), or -1
 * @param minusY      claimed extent below the start, 0.1 mm (-Y), or -1
 * @param fields      every field found, in file order, key to raw value
 */
public record DstHeader(String label, int stitchCount, int colorCount,
                        int plusX, int minusX, int plusY, int minusY,
                        Map<String, String> fields) {

    /** Header size in bytes. */
    public static final int SIZE = 512;

    /** Character that ends the header text. */
    static final int END_OF_TEXT = 0x1A;

    public DstHeader {
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    /**
     * Reads the header from the first 512 bytes of {@code data}.
     * Unreadable characters are replaced; a missing or broken number becomes -1.
     */
    public static DstHeader parse(byte[] data) {
        int len = Math.min(SIZE, data.length);
        Map<String, String> fields = new LinkedHashMap<>();
        int start = 0;
        for (int i = 0; i <= len; i++) {
            boolean boundary = i == len || data[i] == '\r' || data[i] == '\n' || (data[i] & 0xFF) == END_OF_TEXT;
            if (!boundary) {
                continue;
            }
            if (i > start) {
                String line = clean(new String(data, start, i - start, StandardCharsets.ISO_8859_1));
                int colon = line.indexOf(':');
                if (colon == 2) {
                    String key = line.substring(0, 2);
                    fields.putIfAbsent(key, line.substring(3).trim());
                }
            }
            if (i < len && (data[i] & 0xFF) == END_OF_TEXT) {
                break;
            }
            start = i + 1;
        }
        return new DstHeader(
                fields.getOrDefault("LA", ""),
                number(fields.get("ST")), number(fields.get("CO")),
                number(fields.get("+X")), number(fields.get("-X")),
                number(fields.get("+Y")), number(fields.get("-Y")),
                fields);
    }

    /** Builds the 512-byte header for a file the engine writes. */
    public static byte[] build(String label, int stitchCount, int colorCount,
                        int plusX, int minusX, int plusY, int minusY, int ax, int ay) {
        String name = label == null ? "" : label;
        if (name.length() > 16) {
            name = name.substring(0, 16);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("LA:%-16s\r", name));
        sb.append(String.format("ST:%7d\r", stitchCount));
        sb.append(String.format("CO:%3d\r", colorCount));
        sb.append(String.format("+X:%5d\r", plusX));
        sb.append(String.format("-X:%5d\r", minusX));
        sb.append(String.format("+Y:%5d\r", plusY));
        sb.append(String.format("-Y:%5d\r", minusY));
        sb.append(String.format("AX:%s%5d\r", ax >= 0 ? "+" : "-", Math.abs(ax)));
        sb.append(String.format("AY:%s%5d\r", ay >= 0 ? "+" : "-", Math.abs(ay)));
        sb.append("MX:+    0\r");
        sb.append("MY:+    0\r");
        sb.append("PD:******\r");
        byte[] text = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
        byte[] out = new byte[SIZE];
        java.util.Arrays.fill(out, (byte) ' ');
        System.arraycopy(text, 0, out, 0, text.length);
        out[text.length] = (byte) END_OF_TEXT;
        return out;
    }

    private static String clean(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            sb.append(c >= 0x20 && c < 0x7F ? c : '?');
        }
        return sb.toString().trim();
    }

    private static int number(String value) {
        if (value == null) {
            return -1;
        }
        String digits = value.replace("+", "").replace(" ", "");
        try {
            return Math.abs(Integer.parseInt(digits));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
