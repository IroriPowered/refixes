package cc.irori.refixes.early.mixin;

import com.hypixel.hytale.lib.quiche.QuicheNative;
import java.lang.foreign.SymbolLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(QuicheNative.class)
public interface MixinQuicheNativeAccess {

    @Accessor("LOOKUP")
    static SymbolLookup refixes$lookup() {
        throw new AssertionError();
    }
}
