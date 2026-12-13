package cc.irori.refixes.early.mixin;

import cc.irori.refixes.early.util.IncidentCounters;
import cc.irori.refixes.early.util.Logs;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.InteractionSyncData;
import com.hypixel.hytale.server.core.entity.InteractionChain;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(InteractionChain.class)
public class MixinInteractionChain {

    @Unique
    private static final HytaleLogger refixes$LOGGER = Logs.logger();

    @Shadow
    private int tempSyncDataOffset;

    @Shadow
    @Final
    private List<InteractionSyncData> tempSyncData;

    /**
     * @author KabanFriends
     * @reason Skip over a gap in client sync positions instead of throwing; every other case is stock
     */
    @Overwrite
    public void updateSyncPosition(int index) {
        if (index == tempSyncDataOffset) {
            tempSyncDataOffset = index + 1;
        } else if (index > tempSyncDataOffset) {
            IncidentCounters.INTERACTION_SYNC_GAPS_SKIPPED.increment();
            InteractionChain chain = (InteractionChain) (Object) this;
            refixes$LOGGER.atWarning().atMostEvery(1, TimeUnit.MINUTES).log(
                    "A client skipped ahead in interaction %s (chain %d): it sent step %d while the server"
                            + " expected step %d. The skipped steps were dropped and the interaction continues."
                            + " Occasional lag spikes cause this; constant repeats point to a client or mod sending"
                            + " bad interaction data.",
                    chain.getType(), chain.getChainId(), index, tempSyncDataOffset);
            tempSyncData
                    .subList(0, Math.min(index + 1 - tempSyncDataOffset, tempSyncData.size()))
                    .clear();
            tempSyncDataOffset = index + 1;
        }
    }
}
