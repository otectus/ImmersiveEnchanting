package com.otectus.immersiveenchantment.test;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

/**
 * A deliberately odd enchantment from a namespace Immersive Enchantment knows nothing about: very rare, levels 2-6, and
 * a minimum cost that falls as the level rises. It rolls at the table like any other, proving unknown modded
 * enchantments need no integration.
 */
@Mod.EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TestContent {
    public static final ResourceLocation ODD_ID = new ResourceLocation("ie_test", "odd_binding");
    public static final ResourceLocation DISABLED_ID = new ResourceLocation("ie_test", "profile_disabled");
    public static Enchantment odd;
    public static Enchantment profileDisabled;

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.ENCHANTMENT, helper -> {
            odd = new OddEnchantment();
            helper.register(ODD_ID, odd);
            profileDisabled = new Enchantment(Enchantment.Rarity.COMMON, EnchantmentCategory.FISHING_ROD, EquipmentSlot.values()) {
                @Override public int getMinCost(int level) { return 1; }
                @Override public int getMaxCost(int level) { return 60; }
            };
            helper.register(DISABLED_ID, profileDisabled);
        });
    }

    static final class OddEnchantment extends Enchantment {
        OddEnchantment() {
            super(Rarity.VERY_RARE, EnchantmentCategory.BREAKABLE, EquipmentSlot.values());
        }

        @Override
        public int getMinLevel() {
            return 2;
        }

        @Override
        public int getMaxLevel() {
            return 6;
        }

        @Override
        public int getMinCost(int level) {
            return 40 - level * 3;
        }

        @Override
        public int getMaxCost(int level) {
            return getMinCost(level) + 35;
        }
    }

    private TestContent() {}
}
