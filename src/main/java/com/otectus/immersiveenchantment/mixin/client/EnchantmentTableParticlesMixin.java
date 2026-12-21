package com.otectus.immersiveenchantment.mixin.client;

import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps vanilla bookshelf glyph particles from crossing active rhythm tracks during focused play. */
@Mixin(EnchantmentTableBlock.class)
public abstract class EnchantmentTableParticlesMixin {
    @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void immersiveenchantment$quietDuringPlay(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (TableSceneRenderer.suppressesShelfParticlesAt(pos)) ci.cancel();
    }
}
