package com.otectus.immersiveenchantment.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.EnchantTableRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnchantingTableBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

/**
 * Prevents drawing a duplicate vanilla (or Easy Magic subclass) floating book/item on the exact enchanting table
 * currently owned by {@link TableSceneRenderer}. Idle tables and unrelated renderers remain untouched.
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Shadow
    @Nullable
    public abstract <E extends BlockEntity> BlockEntityRenderer<E> getRenderer(E blockEntity);

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private <E extends BlockEntity> void immersiveenchantment$suppressReplacedTableBer(
            E blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, CallbackInfo ci) {
        if (blockEntity instanceof EnchantingTableBlockEntity
                && getRenderer(blockEntity) instanceof EnchantTableRenderer
                && TableSceneRenderer.suppressesVanillaBookAt(blockEntity.getBlockPos())) {
            ci.cancel();
        }
    }
}
