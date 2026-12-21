package com.otectus.immersiveenchantment.registry;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Ritual and table sounds. Every cue is also shown visually; nothing requires hearing. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ImmersiveEnchantment.MOD_ID);

    public static final RegistryObject<SoundEvent> RITUAL_BEGIN = register("ritual.begin");
    public static final RegistryObject<SoundEvent> COUNT_TICK = register("ritual.count_tick");
    public static final RegistryObject<SoundEvent> RUNE_PERFECT = register("rune.perfect");
    public static final RegistryObject<SoundEvent> RUNE_GOOD = register("rune.good");
    public static final RegistryObject<SoundEvent> RUNE_GRAZE = register("rune.graze");
    public static final RegistryObject<SoundEvent> RUNE_MISS = register("rune.miss");
    public static final RegistryObject<SoundEvent> RUNE_STRAY = register("rune.stray");
    public static final RegistryObject<SoundEvent> HOLD_PULSE = register("rune.hold_pulse");
    public static final RegistryObject<SoundEvent> HOLD_RELEASE = register("rune.hold_release");
    public static final RegistryObject<SoundEvent> RITUAL_SUCCESS = register("ritual.success");
    public static final RegistryObject<SoundEvent> RITUAL_PERFECT = register("ritual.perfect");
    public static final RegistryObject<SoundEvent> RITUAL_FRAYED = register("ritual.frayed");
    public static final RegistryObject<SoundEvent> RITUAL_FAILURE = register("ritual.failure");

    public static final RegistryObject<SoundEvent> TABLE_PLACE_ITEM = register("table.place_item");
    public static final RegistryObject<SoundEvent> TABLE_PLACE_BOOK = register("table.place_book");
    public static final RegistryObject<SoundEvent> TABLE_SEAT_FUEL = register("table.seat_fuel");
    public static final RegistryObject<SoundEvent> TABLE_TAKE = register("table.take");
    public static final RegistryObject<SoundEvent> TABLE_PAGE = register("table.page");
    public static final RegistryObject<SoundEvent> TABLE_BOOKMARK = register("table.bookmark");
    public static final RegistryObject<SoundEvent> TABLE_SEAL = register("table.seal");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ImmersiveEnchantment.id(name)));
    }

    private ModSounds() {}
}
