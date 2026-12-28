package com.otectus.immersiveenchantment.compat.easymagic;

import com.otectus.immersiveenchanting.api.OfferSnapshot;
import com.otectus.immersiveenchanting.api.TablePresentationCapability;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import com.otectus.immersiveenchantment.enchanting.VanillaEnchantingAdapter;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Easy Magic 21.1.x ({@code fuzs.easymagic.world.inventory.ModEnchantmentMenu}). Its menu subclasses the vanilla one:
 * it swaps the vanilla item container for the table's persistent inventory (through the same field this mod reads),
 * builds offers with the vanilla private {@code getEnchantmentList}, and delegates offer buttons 0-2 to the vanilla
 * {@code clickMenuButton}. So capture and application are exactly the vanilla adapter's, and:
 * <ul>
 *   <li>the reroll button (id 4) is not an offer and is never intercepted or guarded, and a ritual never rerolls;</li>
 *   <li>items and lapis stay in the table's own inventory; a ritual closed mid-way is settled against it by the
 *       session tick, because this menu's {@code removed} does not call the vanilla one;</li>
 *   <li>offer previews follow Easy Magic's own offer updates through the vanilla offer arrays.</li>
 * </ul>
 * Needs no compile-time dependency: the menu is recognised by class name.
 */
public final class EasyMagicAdapter extends VanillaEnchantingAdapter {
    public static final ResourceLocation ID = ImmersiveEnchantment.id("easymagic");
    static final String MENU_CLASS = "fuzs.easymagic.world.inventory.ModEnchantmentMenu";
    public static final int REROLL_BUTTON_ID = 4;
    private static final int REROLL_CATALYST_SLOT = 38;

    private static volatile Method canUseRerollWithPlayerMethod;
    private static volatile Method canUseRerollNoArgMethod;
    private static volatile Method rerollCatalystCountMethod;
    private static volatile Field cluesField;
    private static volatile boolean reflectionChecked;

    private final TablePresentationCapability capability = new TablePresentationCapability() {
        @Override
        public boolean persistentInventory() {
            return true;
        }

        @Override
        public List<TableAction> extraActions(ServerPlayer player, AbstractContainerMenu menu) {
            if (!supportsMenu(menu)) return List.of();
            boolean canReroll = queryCanUseReroll(player, menu);
            int catalysts = queryRerollCatalysts(menu);
            boolean hasItem = !menu.slots.isEmpty() && !menu.getSlot(0).getItem().isEmpty();
            boolean hasOffers = menu instanceof EnchantmentMenu em && (em.costs[0] > 0 || em.costs[1] > 0 || em.costs[2] > 0);
            if (!hasItem || !hasOffers) return List.of();
            Component costHint = catalysts >= 0
                    ? Component.translatable("immersive_enchanting.table.action.reroll_catalyst", catalysts)
                    : Component.translatable("immersive_enchanting.table.action.reroll_hint");
            return List.of(new TableAction(REROLL_BUTTON_ID,
                    Component.translatable("immersive_enchanting.table.action.reroll"),
                    costHint, canReroll));
        }
    };

    private static void ensureReflection(AbstractContainerMenu menu) {
        if (reflectionChecked) return;
        reflectionChecked = true;
        Class<?> cls = menu.getClass();
        try {
            canUseRerollWithPlayerMethod = cls.getMethod("canUseReroll", Player.class);
        } catch (ReflectiveOperationException ignored) {
            try {
                canUseRerollNoArgMethod = cls.getMethod("canUseReroll");
            } catch (ReflectiveOperationException ignored2) {
                canUseRerollNoArgMethod = null;
            }
        }
        try {
            rerollCatalystCountMethod = cls.getMethod("getRerollCatalystCount");
        } catch (ReflectiveOperationException ignored) {
            rerollCatalystCountMethod = null;
        }
        try {
            cluesField = cls.getField("clues");
        } catch (ReflectiveOperationException ignored) {
            cluesField = null;
        }
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private static EnchantmentInstance queryEasyMagicClue(AbstractContainerMenu menu, int offerIndex) {
        ensureReflection(menu);
        Field f = cluesField;
        if (f == null || offerIndex < 0 || offerIndex > 2) return null;
        try {
            Object raw = f.get(menu);
            if (raw instanceof List<?> list && offerIndex < list.size() && list.get(offerIndex) instanceof List<?> offerClues && !offerClues.isEmpty()) {
                Object first = offerClues.get(0);
                if (first instanceof EnchantmentInstance inst) return inst;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
        return null;
    }

    private static boolean queryCanUseReroll(Player player, AbstractContainerMenu menu) {
        ensureReflection(menu);
        try {
            Method withPlayer = canUseRerollWithPlayerMethod;
            if (withPlayer != null) return Boolean.TRUE.equals(withPlayer.invoke(menu, player));
            Method noArg = canUseRerollNoArgMethod;
            if (noArg != null) return Boolean.TRUE.equals(noArg.invoke(menu));
        } catch (ReflectiveOperationException ignored) {
        }
        return false;
    }

    private static int queryRerollCatalysts(AbstractContainerMenu menu) {
        ensureReflection(menu);
        Method m = rerollCatalystCountMethod;
        if (m == null) return -1;
        try {
            Object v = m.invoke(menu);
            return v instanceof Integer i ? i : -1;
        } catch (ReflectiveOperationException e) {
            return -1;
        }
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public boolean supportsMenu(AbstractContainerMenu menu) {
        return menu instanceof EnchantmentMenu && menu.getClass().getName().equals(MENU_CLASS);
    }

    @Override
    public Optional<TablePresentationCapability> tablePresentation(ServerPlayer player, AbstractContainerMenu menu) {
        return supportsMenu(menu) && position(player, menu).isPresent() ? Optional.of(capability) : Optional.empty();
    }

    @Override
    public boolean supportsPhysicalTableClient(AbstractContainerMenu menu) {
        return supportsMenu(menu);
    }

    @Override
    public Optional<OfferSnapshot> snapshot(ServerPlayer player, AbstractContainerMenu menu, int offerIndex) {
        Optional<OfferSnapshot> baseOpt = super.snapshot(player, menu, offerIndex);
        if (baseOpt.isEmpty() || !supportsMenu(menu)) return baseOpt;
        OfferSnapshot base = baseOpt.get();
        if (base.primaryClueId() != null) return baseOpt;
        EnchantmentInstance clue = queryEasyMagicClue(menu, offerIndex);
        if (clue == null) return baseOpt;
        ResourceLocation clueId = EnchantmentSupport.id(clue.enchantment);
        if (clueId == null) return baseOpt;
        return Optional.of(new OfferSnapshot(
                base.containerId(), base.offerIndex(), base.displayedRequirement(), base.cost(),
                clueId, clue.level, base.plannedEnchantments(), base.itemFingerprint(),
                base.playerEnchantSeed(), base.difficultyScale(), base.isBook(), base.adapterData()));
    }

    @Override
    public long offerStateKey(ServerPlayer player, AbstractContainerMenu menu) {
        long base = super.offerStateKey(player, menu);
        if (base == 0L) return 0L;
        long h = base * 31 + (queryCanUseReroll(player, menu) ? 1 : 0);
        h = h * 31 + queryRerollCatalysts(menu);
        for (int k = 0; k < 3; k++) {
            EnchantmentInstance clue = queryEasyMagicClue(menu, k);
            if (clue != null) {
                ResourceLocation id = EnchantmentSupport.id(clue.enchantment);
                h = h * 31 + (id == null ? 0 : id.hashCode());
                h = h * 31 + clue.level;
            }
        }
        if (menu.slots.size() > REROLL_CATALYST_SLOT) {
            ItemStack cat = menu.getSlot(REROLL_CATALYST_SLOT).getItem();
            h = h * 31 + cat.getCount();
        }
        return h == 0 ? 1 : h;
    }
}
