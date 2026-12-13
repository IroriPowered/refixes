package cc.irori.refixes.early.mixin;

import cc.irori.hyinit.api.IfHytale;
import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.codec.exception.CodecException;
import com.hypixel.hytale.codec.exception.CodecValidationException;
import com.hypixel.hytale.codec.util.RawJsonReader;
import com.hypixel.hytale.common.plugin.PluginManifest;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.logger.sentry.SkipSentryException;
import com.hypixel.hytale.server.core.plugin.PluginManager;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.nio.file.Path;
import java.util.logging.Level;
import javax.annotation.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@IfHytale("<0.9.0-0")
@Mixin(PluginManager.class)
public abstract class MixinPluginManagerManifestErrors {

    @Shadow
    @Final
    private static HytaleLogger LOGGER;

    @WrapOperation(
            method = "loadPendingJavaPlugin",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lcom/hypixel/hytale/codec/Codec;decodeJson(Lcom/hypixel/hytale/codec/util/RawJsonReader;Lcom/hypixel/hytale/codec/ExtraInfo;)Ljava/lang/Object;"),
            require = 1,
            allow = 1)
    private Object refixes$validateInsideHandler(
            Codec<PluginManifest> codec, RawJsonReader reader, ExtraInfo extraInfo, Operation<Object> original) {
        Object manifest = original.call(codec, reader, extraInfo);
        if (manifest != null) {
            extraInfo.getValidationResults().logOrThrowValidatorExceptions(LOGGER);
            refixes$validateTopLevel((PluginManifest) manifest);
        }
        return manifest;
    }

    @WrapMethod(method = "loadManifest")
    @Nullable
    private static PluginManifest refixes$skipInvalidManifest(Path file, Operation<PluginManifest> original) {
        try {
            PluginManifest manifest = original.call(file);
            if (manifest != null) refixes$validateTopLevel(manifest);
            return manifest;
        } catch (CodecException e) {
            LOGGER.at(Level.WARNING).withCause(new SkipSentryException(e)).log("Failed to load manifest %s.", file);
            return null;
        }
    }

    @Unique
    private static void refixes$validateTopLevel(PluginManifest manifest) {
        if (manifest.getGroup() == null)
            throw new CodecValidationException("manifest.json is missing the required 'Group' field");
    }
}
