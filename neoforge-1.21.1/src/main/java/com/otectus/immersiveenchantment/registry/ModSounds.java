package com.otectus.immersiveenchantment.registry;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Ritual and table sounds. Every cue is also shown visually; nothing requires hearing. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, ImmersiveEnchantment.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_BEGIN = register("ritual.begin");
    public static final DeferredHolder<SoundEvent, SoundEvent> COUNT_TICK = register("ritual.count_tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_PERFECT = register("rune.perfect");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_GOOD = register("rune.good");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_GRAZE = register("rune.graze");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_MISS = register("rune.miss");
    public static final DeferredHolder<SoundEvent, SoundEvent> RUNE_STRAY = register("rune.stray");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLD_PULSE = register("rune.hold_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> HOLD_RELEASE = register("rune.hold_release");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_SUCCESS = register("ritual.success");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_PERFECT = register("ritual.perfect");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_FRAYED = register("ritual.frayed");
    public static final DeferredHolder<SoundEvent, SoundEvent> RITUAL_FAILURE = register("ritual.failure");

    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_PLACE_ITEM = register("table.place_item");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_PLACE_BOOK = register("table.place_book");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_SEAT_FUEL = register("table.seat_fuel");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_TAKE = register("table.take");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_PAGE = register("table.page");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_BOOKMARK = register("table.bookmark");
    public static final DeferredHolder<SoundEvent, SoundEvent> TABLE_SEAL = register("table.seal");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ImmersiveEnchantment.id(name)));
    }

    private ModSounds() {}
}
