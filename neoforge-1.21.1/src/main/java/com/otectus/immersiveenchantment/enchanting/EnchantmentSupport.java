package com.otectus.immersiveenchantment.enchanting;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.Enchantment;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.Optional;

/**
 * Minecraft 1.21.1 dynamic-registry enchantment helpers.
 *
 * <p>In 1.21.1, {@link Enchantment} is a data-driven registry object whose legacy {@code Rarity} enum was replaced
 * by an integer {@link Enchantment#getWeight() weight} (1..1024; vanilla uses 10, 5, 2, 1), and whose curse and
 * treasure flags moved to {@link EnchantmentTags#CURSE} and {@link EnchantmentTags#TREASURE}. This class provides
 * a single, documented mapping that preserves 1.20.1 difficulty calculations, arcane value curves, and datapack
 * rarity selectors identically across vanilla and modded datapack enchantments.
 */
public final class EnchantmentSupport {
    public static final ResourceLocation UNREGISTERED = ResourceLocation.fromNamespaceAndPath("unknown", "unregistered");

    /**
     * Compatibility rarity buckets matching Minecraft 1.20.1 {@code Enchantment.Rarity}:
     * <ul>
     *   <li>{@code weight >= 10} -&gt; {@link #COMMON} (0)</li>
     *   <li>{@code weight >= 5}  -&gt; {@link #UNCOMMON} (1)</li>
     *   <li>{@code weight >= 2}  -&gt; {@link #RARE} (2)</li>
     *   <li>{@code weight <= 1}  -&gt; {@link #VERY_RARE} (3)</li>
     * </ul>
     */
    public enum Rarity {
        COMMON(0),
        UNCOMMON(1),
        RARE(2),
        VERY_RARE(3);

        private final int rank;

        Rarity(int rank) {
            this.rank = rank;
        }

        public int rank() {
            return rank;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Rarity fromWeight(int weight) {
            if (weight >= 10) return COMMON;
            if (weight >= 5) return UNCOMMON;
            if (weight >= 2) return RARE;
            return VERY_RARE;
        }

        public static Rarity of(Enchantment enchantment) {
            return fromWeight(enchantment.getWeight());
        }

        public static Rarity of(Holder<Enchantment> holder) {
            return fromWeight(holder.value().getWeight());
        }

        public static Rarity parse(String name) {
            return Rarity.valueOf(name.toUpperCase(Locale.ROOT));
        }
    }

    public static ResourceLocation id(Holder<Enchantment> holder) {
        return holder.unwrapKey().map(ResourceKey::location).orElse(UNREGISTERED);
    }

    public static int rarityRank(Holder<Enchantment> holder) {
        return Rarity.of(holder).rank();
    }

    public static String rarityName(Holder<Enchantment> holder) {
        return Rarity.of(holder).id();
    }

    public static boolean isCurse(Holder<Enchantment> holder) {
        return holder.is(EnchantmentTags.CURSE);
    }

    public static boolean isTreasure(Holder<Enchantment> holder) {
        return holder.is(EnchantmentTags.TREASURE);
    }

    public static boolean same(Holder<Enchantment> a, Holder<Enchantment> b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        Optional<ResourceKey<Enchantment>> ka = a.unwrapKey();
        Optional<ResourceKey<Enchantment>> kb = b.unwrapKey();
        if (ka.isPresent() && kb.isPresent()) return ka.get().equals(kb.get());
        return a.equals(b) || a.value().equals(b.value());
    }

    public static Component fullName(@Nullable RegistryAccess access, ResourceLocation id, int level) {
        if (access != null && id != null) {
            var reg = access.registry(Registries.ENCHANTMENT);
            if (reg.isPresent()) {
                Optional<Holder.Reference<Enchantment>> holder = reg.get().getHolder(id);
                if (holder.isPresent()) {
                    return Enchantment.getFullname(holder.get(), level);
                }
            }
        }
        return Component.literal(id + " " + level);
    }

    private EnchantmentSupport() {}
}
