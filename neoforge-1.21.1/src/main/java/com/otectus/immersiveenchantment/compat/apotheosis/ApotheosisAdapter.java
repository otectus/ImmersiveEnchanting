package com.otectus.immersiveenchantment.compat.apotheosis;

import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchanting.api.ApplyResult;
import com.otectus.immersiveenchanting.api.ChargePolicy;
import com.otectus.immersiveenchanting.api.CostSnapshot;
import com.otectus.immersiveenchanting.api.DifficultyScale;
import com.otectus.immersiveenchanting.api.EnchantingContextAdapter;
import com.otectus.immersiveenchanting.api.ItemFingerprint;
import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchanting.api.RitualOutcome;
import com.otectus.immersiveenchanting.api.RitualSessionView;
import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.config.ServerConfig;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import com.otectus.immersiveenchantment.mixin.EnchantmentMenuAccessor;
import dev.shadowsoffire.apothic_enchanting.Ench;
import dev.shadowsoffire.apothic_enchanting.asm.EnchHooks;
import dev.shadowsoffire.apothic_enchanting.table.ApothEnchantmentMenu;
import dev.shadowsoffire.apothic_enchanting.table.EnchantmentTableStats;
import dev.shadowsoffire.apothic_enchanting.table.infusion.InfusionRecipe;
import dev.shadowsoffire.apothic_enchanting.util.MiscUtil;
import dev.shadowsoffire.placebo.util.EnchantmentUtils;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.CommonHooks;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Apothic Enchanting 1.6.x ({@code ApothEnchantmentMenu} and subclasses such as {@code RavenEnchantmentMenu}).
 *
 * <p>Apothic Enchanting owns selection (Eterna, Quanta, Arcana, Stability, clues, blacklists, treasure shelves), so
 * the plan comes from its own private {@code getEnchantmentList}, not vanilla's. Application mirrors its
 * {@code clickMenuButton}: the experience cost is in points ({@code MiscUtil#getExpCostForSlot}), the seed is
 * advanced without charging levels, items are enchanted through {@code Item#applyEnchantments}, lapis comes from the
 * table's own inventory, and both {@code Ench.Triggers.ENCHANTED} and {@code CriteriaTriggers.ENCHANTED_ITEM} fire.
 *
 * <p>Infusion (slot 3 when an {@link InfusionRecipe} matches) transforms the item instead of enchanting it. It needs a
 * full binding (Stable or Perfect); any lesser result is charged as a failure and leaves the item as it was.
 *
 * <p>Difficulty uses {@code apotheosisReferenceMaxCost} (default 50) instead of vanilla's 30, so Apothic's high
 * levels spread across the tiers instead of all landing in the hardest one. Level caps come from Apothic's own
 * configuration ({@code EnchHooks#getMaxLevel}), so a Sharpness IX roll ranks above Sharpness V.
 */
public final class ApotheosisAdapter implements EnchantingContextAdapter {
    public static final ResourceLocation ID = ImmersiveEnchantment.id("apotheosis");

    private final Method getEnchantmentList;
    private final Field stats;

    ApotheosisAdapter() throws ReflectiveOperationException {
        this.getEnchantmentList = ApothEnchantmentMenu.class.getDeclaredMethod("getEnchantmentList",
                ItemStack.class, int.class, int.class);
        this.getEnchantmentList.setAccessible(true);
        this.stats = ApothEnchantmentMenu.class.getDeclaredField("stats");
        this.stats.setAccessible(true);
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public int priority() {
        return 100;
    }

    /** Apothic's configured cap (e.g. Sharpness IX), which vanilla's {@code getMaxLevel} does not report. */
    @Override
    public int maxLevel(Holder<Enchantment> enchantment) {
        return EnchHooks.getMaxLevel(enchantment.value());
    }

    @Override
    public boolean isTreasure(Holder<Enchantment> enchantment) {
        return EnchantmentSupport.isTreasure(enchantment);
    }

    @Override
    public boolean supportsMenu(AbstractContainerMenu menu) {
        return menu instanceof ApothEnchantmentMenu;
    }

    private static Container slots(ApothEnchantmentMenu menu) {
        return ((EnchantmentMenuAccessor) menu).immersiveenchantment$getEnchantSlots();
    }

    private EnchantmentTableStats stats(ApothEnchantmentMenu menu) {
        try {
            return (EnchantmentTableStats) stats.get(menu);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("cannot read Apothic Enchanting table stats", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<EnchantmentInstance> plan(ApothEnchantmentMenu menu, ItemStack item, int offer, int level) {
        try {
            return (List<EnchantmentInstance>) getEnchantmentList.invoke(menu, item, offer, level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot read the Apothic Enchanting offer", e);
        }
    }

    @Override
    public Optional<OfferSnapshot> snapshot(ServerPlayer player, AbstractContainerMenu menu, int offerIndex) {
        if (!(menu instanceof ApothEnchantmentMenu m) || offerIndex < 0 || offerIndex > 2) return Optional.empty();
        int level = m.costs[offerIndex];
        ItemStack item = slots(m).getItem(0);
        if (level <= 0 || item.isEmpty()) return Optional.empty();
        List<EnchantmentInstance> list = plan(m, item, offerIndex, level);
        IdMap<Holder<Enchantment>> idmap = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
        Holder<Enchantment> clue = idmap.byId(m.enchantClue[offerIndex]);
        ResourceLocation clueId = clue == null ? null : EnchantmentSupport.id(clue);
        CompoundTag data = new CompoundTag();
        boolean infusion = list != null && !list.isEmpty() && list.get(0).enchantment.is(Ench.Enchantments.INFUSION);
        data.putBoolean("infusion", infusion);
        return Optional.of(new OfferSnapshot(m.containerId, offerIndex, level,
                new CostSnapshot(0, MiscUtil.getExpCostForSlot(level, offerIndex), offerIndex + 1, level), clueId,
                m.levelClue[offerIndex], list == null ? List.of() : list, ItemFingerprint.of(item), m.getEnchantmentSeed(),
                new DifficultyScale(ServerConfig.get(ServerConfig.APOTHEOSIS_REFERENCE_MAX_COST), 1.0), item.is(Items.BOOK), data));
    }

    @Override
    public Optional<AbortReason> checkStart(ServerPlayer player, AbstractContainerMenu menu, OfferSnapshot snapshot) {
        if (!(menu instanceof ApothEnchantmentMenu m)) return Optional.of(AbortReason.NOT_SUPPORTED);
        if (snapshot.plannedEnchantments().isEmpty()) return Optional.of(AbortReason.NO_ENCHANTMENTS);
        return canAfford(player, m, snapshot) ? Optional.empty() : Optional.of(AbortReason.CANNOT_AFFORD);
    }

    /** The preconditions of {@code ApothEnchantmentMenu#clickMenuButton}. */
    private static boolean canAfford(ServerPlayer player, ApothEnchantmentMenu m, OfferSnapshot snapshot) {
        int slotCost = snapshot.offerIndex() + 1;
        ItemStack lapis = m.getSlot(1).getItem();
        boolean creative = player.getAbilities().instabuild;
        if ((lapis.isEmpty() || lapis.getCount() < slotCost) && !creative) return false;
        int level = m.costs[snapshot.offerIndex()];
        return level > 0 && !slots(m).getItem(0).isEmpty()
                && (player.experienceLevel >= slotCost && player.experienceLevel >= level || creative);
    }

    @Override
    public boolean stillMatches(ServerPlayer player, AbstractContainerMenu menu, OfferSnapshot snapshot) {
        if (!(menu instanceof ApothEnchantmentMenu m) || player.containerMenu != menu || menu.containerId != snapshot.containerId()) return false;
        if (!menu.stillValid(player)) return false;
        return m.costs[snapshot.offerIndex()] == snapshot.displayedRequirement()
                && m.getEnchantmentSeed() == snapshot.playerEnchantSeed()
                && snapshot.itemFingerprint().matches(slots(m).getItem(0));
    }

    @Override
    public ApplyResult apply(ServerPlayer player, AbstractContainerMenu menu, RitualSessionView session,
                             List<EnchantmentInstance> resolved, RitualOutcome outcome, boolean closing) {
        if (!(menu instanceof ApothEnchantmentMenu m)) return ApplyResult.rejected(AbortReason.MENU_CHANGED);
        EnchantmentMenuAccessor accessor = (EnchantmentMenuAccessor) m;
        Container slots = accessor.immersiveenchantment$getEnchantSlots();
        OfferSnapshot snapshot = session.snapshot();
        int level = snapshot.displayedRequirement();
        int points = snapshot.cost().xpPoints();
        int fuel = snapshot.cost().lapis();
        ItemStack item = slots.getItem(0);
        Slot lapisSlot = m.getSlot(1);
        boolean creative = player.getAbilities().instabuild;
        boolean infusion = snapshot.adapterData().getBoolean("infusion");
        boolean binds = outcome.bindsAnything() && (!infusion || outcome.band().grantsFull());

        if (binds) {
            if (!snapshot.itemFingerprint().matches(item)) return ApplyResult.rejected(AbortReason.ITEM_CHANGED);
            if (m.getEnchantmentSeed() != snapshot.playerEnchantSeed() || player.getEnchantmentSeed() != snapshot.playerEnchantSeed()) {
                return ApplyResult.rejected(AbortReason.OFFER_CHANGED);
            }
            if (!canAfford(player, m, snapshot)) return ApplyResult.rejected(AbortReason.CANNOT_AFFORD);
            EnchantmentTableStats table = stats(m);
            float eterna = table.eterna(player);
            float quanta = table.quanta();
            float arcana = table.arcana();
            boolean stable = table.stable();
            Level world = accessor.immersiveenchantment$getAccess().evaluate((w, p) -> w).orElse(null);
            InfusionRecipe recipe = null;
            if (infusion) {
                if (world == null) return ApplyResult.rejected(AbortReason.MENU_CHANGED);
                recipe = InfusionRecipe.findMatch(world, item, eterna, quanta, arcana);
                if (recipe == null) return ApplyResult.rejected(AbortReason.OFFER_CHANGED);
            }

            // Mutation, in the exact order of ApothEnchantmentMenu#clickMenuButton.
            EnchantmentUtils.chargeExperience(player, points);
            player.onEnchantmentPerformed(item, 0);
            ItemStack result = infusion
                    ? recipe.assemble(item, eterna, quanta, arcana)
                    : item.getItem().applyEnchantments(item, resolved);
            slots.setItem(0, result);
            if (!infusion) {
                CommonHooks.onPlayerEnchantItem(player, result, resolved);
            }
            int lapisCharged = 0;
            if (!creative) lapisCharged = takeLapis(lapisSlot, fuel);
            player.awardStat(Stats.ENCHANT_ITEM);
            Ench.Triggers.ENCHANTED.trigger(player, result, level, eterna, quanta, arcana, stable);
            CriteriaTriggers.ENCHANTED_ITEM.trigger(player, result, level);
            refresh(m, accessor, slots, player, closing);
            accessor.immersiveenchantment$getAccess().execute((w, pos) -> w.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.BLOCKS, 1.0F, w.random.nextFloat() * 0.1F + 0.9F));
            return ApplyResult.applied(result, 0, points, lapisCharged, true);
        }

        // Nothing bound (or an infusion without a full binding): the failure policy, in Apothic's own currency.
        ChargePolicy charge = outcome.failureCharge();
        int pointsCharged = 0;
        if (charge.chargeXp() && points > 0) {
            int amount = Math.min(points, EnchantmentUtils.getExperience(player));
            if (amount > 0 && EnchantmentUtils.chargeExperience(player, amount)) pointsCharged = amount;
        }
        if (charge.advanceSeed()) player.onEnchantmentPerformed(item, 0);
        int lapisCharged = charge.chargeLapis() && !creative ? takeLapis(lapisSlot, fuel) : 0;
        if (pointsCharged > 0 || lapisCharged > 0 || charge.advanceSeed()) refresh(m, accessor, slots, player, closing);
        ApplyResult result = ApplyResult.applied(item, 0, pointsCharged, lapisCharged, charge.advanceSeed());
        return outcome.bindsAnything() ? result.withBound(List.of()) : result;
    }

    private static int takeLapis(Slot slot, int amount) {
        ItemStack lapis = slot.getItem();
        if (lapis.isEmpty()) return 0;
        int taken = Math.min(amount, lapis.getCount());
        ItemStack left = lapis.copy();
        left.shrink(taken);
        slot.set(left.isEmpty() ? ItemStack.EMPTY : left);
        return taken;
    }

    private static void refresh(ApothEnchantmentMenu m, EnchantmentMenuAccessor accessor, Container slots, ServerPlayer player, boolean closing) {
        slots.setChanged();
        accessor.immersiveenchantment$getEnchantmentSeed().set(player.getEnchantmentSeed());
        m.slotsChanged(slots);
        if (!closing) m.broadcastChanges();
    }

    @Override
    public boolean passThrough(ServerPlayer player, AbstractContainerMenu menu, int offerIndex) {
        boolean clicked = menu.clickMenuButton(player, offerIndex);
        if (clicked) menu.broadcastChanges();
        return clicked;
    }

    @Override
    public long offerStateKey(ServerPlayer player, AbstractContainerMenu menu) {
        if (!(menu instanceof ApothEnchantmentMenu m)) return 0L;
        long h = 23;
        for (int k = 0; k < 3; k++) {
            h = h * 31 + m.costs[k];
            h = h * 31 + m.enchantClue[k];
            h = h * 31 + m.levelClue[k];
        }
        h = h * 31 + m.getEnchantmentSeed();
        h = h * 31 + ItemFingerprint.of(slots(m).getItem(0)).hash();
        return h == 0 ? 1 : h;
    }

    private final TablePresentationCapability capability = new TablePresentationCapability() {
        @Override
        public Optional<TableStats> tableStats(ServerPlayer player, AbstractContainerMenu menu) {
            if (!(menu instanceof ApothEnchantmentMenu m)) return Optional.empty();
            try {
                EnchantmentTableStats s = stats(m);
                if (s == null || s == EnchantmentTableStats.INVALID) return Optional.empty();
                return Optional.of(new TableStats(s.eterna(player), s.quanta(), s.arcana(),
                        s.stable() ? 100.0F : 0.0F, s.clues(), s.treasure()));
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }

        @Override
        public boolean isTransformationClue(OfferSnapshot snapshot) {
            return snapshot != null && snapshot.adapterData().getBoolean("infusion");
        }
    };

    @Override
    public Optional<BlockPos> position(ServerPlayer player, AbstractContainerMenu menu) {
        if (!(menu instanceof ApothEnchantmentMenu m)) return Optional.empty();
        return ((EnchantmentMenuAccessor) m).immersiveenchantment$getAccess().evaluate((level, pos) -> pos);
    }

    @Override
    public Optional<TablePresentationCapability> tablePresentation(ServerPlayer player, AbstractContainerMenu menu) {
        if (!(menu instanceof ApothEnchantmentMenu)) return Optional.empty();
        return position(player, menu).isPresent() ? Optional.of(capability) : Optional.empty();
    }

    @Override
    public boolean supportsPhysicalTableClient(AbstractContainerMenu menu) {
        return supportsMenu(menu);
    }
}
