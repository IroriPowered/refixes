package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.exception.CodecValidationException;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.common.plugin.PluginManifest;
import com.hypixel.hytale.logger.sentry.SkipSentryException;
import com.hypixel.hytale.server.core.asset.AssetModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.nio.file.Path;
import java.util.logging.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(AssetModule.class)
public abstract class MixinAssetModuleManifestErrors {

    @WrapOperation(
            method = "loadPackManifest",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/codec/Codec;decodeJson(Lcom/hypixel/hytale/codec/util/RawJsonReader;Lcom/hypixel/hytale/codec/ExtraInfo;)Ljava/lang/Object;"),
            require = 2,
            allow = 2)
    private Object refixes$requireGroup(
            Codec<PluginManifest> codec, RawJsonReader reader, ExtraInfo extraInfo, Operation<Object> original) {
        Object manifest = original.call(codec, reader, extraInfo);
        if (manifest != null && ((PluginManifest) manifest).getGroup() == null)
            throw new CodecValidationException("manifest.json is missing the required 'Group' field");
        return manifest;
    }

    @WrapOperation(
            method = "loadPacksFromDirectory",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/server/core/asset/AssetModule;loadAndRegisterPack(Ljava/nio/file/Path;Z)V"),
            require = 1,
            allow = 1)
    private void refixes$skipFailedPack(AssetModule module, Path packPath, boolean external, Operation<Void> original) {
        try {
            original.call(module, packPath, external);
        } catch (Exception e) {
            module.getLogger()
                    .at(Level.WARNING)
                    .withCause(new SkipSentryException(e))
                    .log("Failed to load pack at %s", packPath);
        }
    }
}
