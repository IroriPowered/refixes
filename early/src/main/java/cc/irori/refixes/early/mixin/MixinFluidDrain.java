package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.fluid.FiniteFluidTicker;
import com.hypixel.hytale.server.core.asset.type.fluid.Fluid;
import com.hypixel.hytale.server.core.asset.type.fluid.FluidTicker;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.FluidSection;
import javax.annotation.Nonnull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@IfHytale("<0.9.0-0")
@Mixin(FiniteFluidTicker.class)
public abstract class MixinFluidDrain {

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 spreadDownwards: stop when the top of the column is in a missing section.
     */
    @Overwrite
    private boolean spreadDownwards(
            @Nonnull FluidTicker.Accessor accessor,
            @Nonnull FluidSection fluidSection,
            BlockSection blockSection,
            @Nonnull FluidSection belowFluidSection,
            @Nonnull BlockSection belowBlockSection,
            int worldX,
            int worldY,
            int worldZ,
            @Nonnull Fluid fluid,
            int fluidId,
            byte fluidLevel,
            int bottomFluidId,
            byte bottomFluidLevel) {
        if (fluidId != bottomFluidId && bottomFluidId != Fluid.EMPTY_ID) return false;
        if (!FluidTicker.canFluidFall(blockSection, belowBlockSection, worldX, worldY, worldZ)) return false;

        int topY = getTopY(accessor, fluidSection, worldX, worldY, worldZ, fluid, fluidId);

        boolean isTopDifferent = ChunkUtil.chunkCoordinate(topY) != fluidSection.getY();
        var topFluidSection = isTopDifferent ? accessor.getFluidSectionByBlock(worldX, topY, worldZ) : fluidSection;
        var topBlockSection = isTopDifferent ? accessor.getBlockSectionByBlock(worldX, topY, worldZ) : blockSection;
        if (topFluidSection == null || topBlockSection == null) return false;

        int topBlockLevel = topFluidSection.getFluidLevel(worldX, topY, worldZ);
        int transferLevel = Math.min(topBlockLevel, fluid.getMaxFluidLevel() - bottomFluidLevel);
        if (transferLevel == 0) return false;
        int newBottomLevel = bottomFluidId == Fluid.EMPTY_ID ? transferLevel : bottomFluidLevel + transferLevel;

        belowFluidSection.setFluid(worldX, worldY - 1, worldZ, fluidId, (byte) newBottomLevel);
        FluidTicker.setTickingSurrounding(accessor, belowBlockSection, worldX, worldY - 1, worldZ);

        boolean updated;
        if (transferLevel == topBlockLevel) {
            updated = topFluidSection.setFluid(worldX, topY, worldZ, Fluid.EMPTY_ID, (byte) 0);
        } else {
            updated = topFluidSection.setFluid(worldX, topY, worldZ, fluidId, (byte) (topBlockLevel - transferLevel));
        }
        FluidTicker.setTickingSurrounding(accessor, topBlockSection, worldX, topY, worldZ);

        return updated;
    }

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 drainFromTopBlock: lower a partly drained block by the drained levels and wake the
     *     blocks around every drained block.
     */
    @Overwrite
    private boolean drainFromTopBlock(
            @Nonnull FluidTicker.Accessor accessor,
            @Nonnull FluidSection fluidSection,
            BlockSection blockSection,
            int worldX,
            int worldY,
            int worldZ,
            @Nonnull Fluid fluid,
            int fluidId,
            byte drainLevels) {
        var topY = getTopY(accessor, fluidSection, worldX, worldY, worldZ, fluid, fluidId);

        var isDifferentSection = ChunkUtil.chunkCoordinate(topY) != fluidSection.getY();
        var topFluidSection = isDifferentSection ? accessor.getFluidSectionByBlock(worldX, topY, worldZ) : fluidSection;
        var topBlockSection = isDifferentSection ? accessor.getBlockSectionByBlock(worldX, topY, worldZ) : blockSection;
        if (topFluidSection == null || topBlockSection == null) return false;

        var topBlockFillLevels = topFluidSection.getFluidLevel(worldX, topY, worldZ);
        if (topBlockFillLevels > drainLevels) {
            FluidTicker.setTickingSurrounding(accessor, topBlockSection, worldX, topY, worldZ);
            return topFluidSection.setFluid(worldX, topY, worldZ, fluidId, (byte) (topBlockFillLevels - drainLevels));
        } else if (topBlockFillLevels == drainLevels) {
            FluidTicker.setTickingSurrounding(accessor, topBlockSection, worldX, topY, worldZ);
            return topFluidSection.setFluid(worldX, topY, worldZ, Fluid.EMPTY_ID, (byte) 0);
        } else {
            int nextY = topY;
            boolean updated = true;
            var nextFluidSection = topFluidSection;
            var nextBlockSection = topBlockSection;
            while (drainLevels > 0) {
                var isDifferent = ChunkUtil.chunkCoordinate(nextY) != nextFluidSection.getY();
                if (isDifferent) {
                    nextFluidSection = accessor.getFluidSectionByBlock(worldX, nextY, worldZ);
                    nextBlockSection = accessor.getBlockSectionByBlock(worldX, nextY, worldZ);
                    if (nextFluidSection == null || nextBlockSection == null) return false;
                }

                int nextFluidLevel = nextFluidSection.getFluidLevel(worldX, nextY, worldZ);
                int transferLevels = Math.min(nextFluidLevel, drainLevels);

                if (transferLevels == nextFluidLevel) {
                    updated &= nextFluidSection.setFluid(worldX, nextY, worldZ, Fluid.EMPTY_ID, (byte) 0);
                } else {
                    updated &= nextFluidSection.setFluid(
                            worldX, nextY, worldZ, fluidId, (byte) (nextFluidLevel - transferLevels));
                }
                FluidTicker.setTickingSurrounding(accessor, nextBlockSection, worldX, nextY, worldZ);

                drainLevels -= (byte) transferLevels;
                nextY--;
            }
            return updated;
        }
    }

    /**
     * @author Refixes
     * @reason Hytale 0.9.0-pre.1 getTopY: stop at a section above that is not loaded.
     */
    @Overwrite
    private int getTopY(
            @Nonnull FluidTicker.Accessor accessor,
            @Nonnull FluidSection fluidSection,
            int worldX,
            int worldY,
            int worldZ,
            @Nonnull Fluid fluid,
            int fluidId) {
        int topY = worldY;
        while (fluidSection.getFluidLevel(worldX, topY, worldZ) == fluid.getMaxFluidLevel()) {
            var aboveFluidSection = fluidSection.getY() == ChunkUtil.chunkCoordinate(topY + 1)
                    ? fluidSection
                    : accessor.getFluidSectionByBlock(worldX, topY + 1, worldZ);
            if (aboveFluidSection == null || aboveFluidSection.getFluidId(worldX, topY + 1, worldZ) != fluidId) break;
            fluidSection = aboveFluidSection;
            topY++;
        }
        return topY;
    }
}
