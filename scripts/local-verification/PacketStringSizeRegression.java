package local.hyinit.verify;

import com.hypixel.hytale.protocol.io.PacketIO;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;

public final class PacketStringSizeRegression {
    private static final String[] CASES = {
        "a\uD800", "\uD800", "\uDC00", "a\uDC00b", "\uD800\uD800\uDC00", "\uD800a", "\uDBFF\uDFFF", "\uD83D\uDE00x", "h\u00E9\u4E16", ""
    };

    private PacketStringSizeRegression() {}

    public static void assertPatched() {
        StringBuilder failures = new StringBuilder();
        for (String value : CASES) {
            int expected = value.getBytes(StandardCharsets.UTF_8).length;
            int counted = PacketIO.utf8ByteLength(value);
            ByteBuf buf = Unpooled.buffer();
            try {
                PacketIO.writeVarString(buf, value, 4096);
                if (counted != expected || PacketIO.stringSize(value) != buf.readableBytes()) {
                    failures.append(String.format(" %s: counted %d, written %d (size %d, wire %d);",
                            escape(value), counted, expected, PacketIO.stringSize(value), buf.readableBytes()));
                }
            } finally {
                buf.release();
            }
        }
        if (!failures.isEmpty()) {
            throw new AssertionError("PacketIO string size does not match the written bytes:" + failures);
        }
        System.out.println("[LocalVerify] Packet string size regression PASS (" + CASES.length + " strings)");
    }

    private static String escape(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            out.append(c < 0x80 ? String.valueOf(c) : String.format("\\u%04X", (int) c));
        }
        return out.append('"').toString();
    }
}
