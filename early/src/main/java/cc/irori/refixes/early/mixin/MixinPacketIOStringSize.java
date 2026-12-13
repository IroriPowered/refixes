package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.protocol.io.PacketIO;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@IfHytale("<0.9.0-0")
@Mixin(PacketIO.class)
public abstract class MixinPacketIOStringSize {

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 fix: a high surrogate counts 4 bytes only with a following low surrogate.
     */
    @Overwrite
    public static int utf8ByteLength(@Nonnull String s) {
        int len = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x80) {
                len++;
            } else if (c < 0x800) {
                len += 2;
            } else if (Character.isHighSurrogate(c)
                    && i + 1 < s.length()
                    && Character.isLowSurrogate(s.charAt(i + 1))) {
                len += 4;
                i++;
            } else if (Character.isSurrogate(c)) {
                len++;
            } else {
                len += 3;
            }
        }
        return len;
    }
}
