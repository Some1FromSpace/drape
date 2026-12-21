package dev.drape.mixin;

import dev.drape.mc.CapeTexture;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps the cape (and elytra) texture on your own player only. */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void drape$replaceCape(CallbackInfoReturnable<PlayerSkin> info) {
        ClientAsset.Texture cape = CapeTexture.asset();
        if (cape == null || !((Object) this instanceof LocalPlayer)) return;
        PlayerSkin skin = info.getReturnValue();
        info.setReturnValue(new PlayerSkin(skin.body(), cape, cape, skin.model(), skin.secure()));
    }
}
