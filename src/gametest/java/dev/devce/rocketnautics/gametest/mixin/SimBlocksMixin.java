package dev.devce.rocketnautics.gametest.mixin;

import dev.simulated_team.simulated.index.SimBlocks;
import net.neoforged.fml.loading.FMLEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the dev game test server start. Simulated 1.3.2's {@code SimBlocks.register()} only adds three blocks to
 * Create's wrench radial-menu blacklist, through {@code RadialWrenchMenu}, a client screen, so a dedicated server
 * stops at mod construction ("Attempted to load class net/minecraft/client/gui/screens/Screen for invalid dist
 * DEDICATED_SERVER"). The test server has no wrench menu, so skipping it there changes nothing it tests.
 */
@Mixin(value = SimBlocks.class, remap = false)
public class SimBlocksMixin {

    @Inject(method = "register", at = @At("HEAD"), cancellable = true)
    private static void rocketnauticsGametest$skipWrenchMenuOnServer(CallbackInfo ci) {
        if (FMLEnvironment.dist.isDedicatedServer()) ci.cancel();
    }
}
