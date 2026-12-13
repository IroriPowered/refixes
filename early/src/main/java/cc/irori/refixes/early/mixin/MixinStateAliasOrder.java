package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.StateData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(StateData.class)
public abstract class MixinStateAliasOrder {

    @WrapOperation(
            method = "lambda$static$0",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
            require = 1,
            allow = 1)
    private static Object refixes$putPreferredAlias(
            Map<Object, Object> map, Object block, Object state, Operation<Object> original) {
        return map.merge(block, state, (current, other) -> refixes$preferredAlias((String) current, (String) other));
    }

    @Unique
    private static String refixes$preferredAlias(String current, String other) {
        if (current.equals(StateData.NULL_STATE_ID)) return other;
        if (other.equals(StateData.NULL_STATE_ID)) return current;
        return current.compareTo(other) <= 0 ? current : other;
    }
}
