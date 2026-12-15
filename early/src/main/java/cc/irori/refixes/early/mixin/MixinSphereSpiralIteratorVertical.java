package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.duck.VerticalViewLimit;
import cc.irori.refixes.early.util.PatchCounters;
import com.hypixel.hytale.math.iterator.SpherePosition;
import com.hypixel.hytale.math.iterator.SphereSpiralIterator;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SphereSpiralIterator.class)
public abstract class MixinSphereSpiralIteratorVertical implements VerticalViewLimit {
    @Shadow
    private int centerX;

    @Shadow
    private int centerY;

    @Shadow
    private int centerZ;

    @Shadow
    @Final
    private SpherePosition position;

    @Unique
    private static final int LEAD_RADIUS_SQ = VerticalViewLimit.LEAD_RADIUS * VerticalViewLimit.LEAD_RADIUS;

    @Unique
    private volatile int refixes$maxDy = NONE;

    @Override
    public void refixes$setMaxDy(int maxDy) {
        refixes$maxDy = maxDy;
    }

    @Override
    public int refixes$getMaxDy() {
        return refixes$maxDy;
    }

    @Inject(method = "containsOffset", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void refixes$clipOffset(int dx, int dy, int dz, CallbackInfoReturnable<Boolean> cir) {
        int maxDy = refixes$maxDy;
        if (maxDy != NONE && !refixes$inSlab(maxDy, dx, dy, dz)) cir.setReturnValue(false);
    }

    @Unique
    private static boolean refixes$inSlab(int maxDy, int dx, int dy, int dz) {
        int ady = dy < 0 ? -dy : dy;
        return ady <= maxDy || (ady == maxDy + 1 && dx * dx + dz * dz <= LEAD_RADIUS_SQ);
    }

    @WrapMethod(method = "advance", require = 1)
    private boolean refixes$skipOutsideSlab(Operation<Boolean> original) {
        int maxDy = refixes$maxDy;
        if (maxDy == NONE) return original.call();
        while (original.call()) {
            if (refixes$inSlab(maxDy, position.x - centerX, position.y - centerY, position.z - centerZ)) return true;
            if (PatchCounters.ENABLED) PatchCounters.CUBIC_VERTICAL_RADIUS.countEffect();
        }
        return false;
    }
}
