package com.otectus.immersiveenchantment.mixin.client;

import com.otectus.immersiveenchantment.client.table.FocusCoordinatorBridge;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional client camera choreography hook. Runs only on the main camera while the Living Grimoire owns the shot.
 * Never mutates the player entity's position, rotation, reach or saved options.
 */
@Mixin(value = Camera.class, priority = 1500)
public abstract class CameraMixin {
    @Shadow private boolean detached;

    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void immersiveenchantment$tableCamera(BlockGetter level, Entity entity, boolean detachedView,
                                                 boolean mirrored, float partialTick, CallbackInfo ci) {
        if (FocusCoordinatorBridge.hasOtherOwner(TableFocus.OWNER_ID)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null || (Object) this != mc.gameRenderer.getMainCamera()) return;
        TableCamera.Pose pose = TableCamera.onCameraSetup((Camera) (Object) this, partialTick);
        if (pose == null) return;
        setPosition(pose.pos().x, pose.pos().y, pose.pos().z);
        setRotation(pose.yaw(), pose.pitch());
        if (pose.detached()) this.detached = false;
    }
}
