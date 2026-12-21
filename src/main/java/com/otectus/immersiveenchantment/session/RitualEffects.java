package com.otectus.immersiveenchantment.session;

import com.otectus.immersiveenchantment.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * What bystanders see and hear at the table when a ritual resolves. The enchanter hears their richer band-specific
 * finish locally; bystanders receive only a coarse applied vs. unbound world cue so score bands stay private.
 */
final class RitualEffects {

    static void play(ServerPlayer player, RitualSession session, boolean anythingBound) {
        BlockPos pos = session.adapter().position(player, session.menu()).orElse(null);
        if (pos == null) return;
        ServerLevel level = player.serverLevel();
        double x = pos.getX() + 0.5, y = pos.getY() + 1.05, z = pos.getZ() + 0.5;
        SoundEvent sound = anythingBound ? ModSounds.RITUAL_SUCCESS.get() : ModSounds.RITUAL_FAILURE.get();
        level.playSound(player, pos, sound, SoundSource.BLOCKS, 0.75F, 1.0F);
        if (anythingBound) {
            level.sendParticles(ParticleTypes.ENCHANT, x, y + 0.25, z, 36, 0.5, 0.35, 0.5, 0.65);
        } else {
            level.sendParticles(ParticleTypes.SMOKE, x, y, z, 10, 0.25, 0.15, 0.25, 0.015);
        }
    }

    private RitualEffects() {}
}
