package com.otectus.immersiveenchantment.smoketest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Separate QA companion. The oversized model deliberately crosses the entire playfield. */
@Mod(SmokeTestAgent.MOD_ID)
public class SmokeTestAgent {
    public static final String MOD_ID = "immersive_enchanting_smoketest";
    public static final String OUTPUT_PROPERTY = "immersive_enchanting.smoketest.output";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    static final DeferredItem<Item> OVERSIZED = ITEMS.register("oversized_sword",
            () -> new SwordItem(Tiers.DIAMOND, new Item.Properties()
                    .attributes(SwordItem.createAttributes(Tiers.DIAMOND, 3, -2.4F))));

    public SmokeTestAgent(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
