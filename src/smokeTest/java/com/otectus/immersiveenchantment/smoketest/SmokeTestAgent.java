package com.otectus.immersiveenchantment.smoketest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Separate QA companion. The oversized model deliberately crosses the entire playfield. */
@Mod(SmokeTestAgent.MOD_ID)
public class SmokeTestAgent {
    public static final String MOD_ID = "immersive_enchanting_smoketest";
    public static final String OUTPUT_PROPERTY = "immersive_enchanting.smoketest.output";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    static final RegistryObject<Item> OVERSIZED = ITEMS.register("oversized_sword",
            () -> new SwordItem(Tiers.DIAMOND, 3, -2.4F, new Item.Properties()));

    public SmokeTestAgent() {
        ITEMS.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
