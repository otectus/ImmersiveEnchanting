package com.otectus.immersiveenchantment.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otectus.immersiveenchantment.client.table.FocusCoordinatorBridge;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses view bobbing while the Living Grimoire owns the camera shot so rhythm tracks stay rock-steady. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true, require = 0)
    private void immersiveenchantment$noBobWhileFocused(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (!FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID) && TableCamera.ownsCamera()) ci.cancel();
    }
}
