package com.otectus.immersiveenchantment.client.render.table;

import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.OfferEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One authoritative cost model used by the grimoire and the classic-screen integration. */
public record CostRow(Experience experience, int experienceAmount, int fuelAmount, State state) {
    public enum Experience { LEVELS, POINTS }
    public enum State { QUOTED, SPENT, PENDING }

    private static final class Sprites { static final ItemStack LAPIS = new ItemStack(Items.LAPIS_LAZULI); }

    public CostRow {
        experienceAmount = Math.max(0, experienceAmount);
        fuelAmount = Math.max(0, fuelAmount);
    }

    public static CostRow quote(OfferEntry entry) {
        if (entry == null) return pending();
        return entry.xpPointsCost() > 0
                ? new CostRow(Experience.POINTS, entry.xpPointsCost(), entry.fuelCost(), State.QUOTED)
                : new CostRow(Experience.LEVELS, entry.xpLevelsCost(), entry.fuelCost(), State.QUOTED);
    }

    /** Uses only server-confirmed receipt values; never repeats a pre-ritual quote. */
    public static CostRow spent(ResultView view) {
        if (view == null) return pending();
        return view.xpPoints() > 0
                ? new CostRow(Experience.POINTS, view.xpPoints(), view.lapis(), State.SPENT)
                : new CostRow(Experience.LEVELS, view.xpLevels(), view.lapis(), State.SPENT);
    }

    public static CostRow pending() {
        return new CostRow(Experience.LEVELS, 0, 0, State.PENDING);
    }

    public boolean free() {
        return state != State.PENDING && experienceAmount == 0 && fuelAmount == 0;
    }

    public Component description() {
        if (state == State.PENDING) return Component.translatable("immersive_enchanting.cost.pending");
        if (free()) return Component.translatable(state == State.SPENT
                ? "immersive_enchanting.cost.spent_free" : "immersive_enchanting.cost.free");
        String key = experience == Experience.POINTS
                ? "immersive_enchanting.cost." + (state == State.SPENT ? "spent_points" : "quote_points")
                : "immersive_enchanting.cost." + (state == State.SPENT ? "spent_levels" : "quote_levels");
        var page = TableFocus.page();
        Component fuel = page == null ? Items.LAPIS_LAZULI.getDescription() : page.fuelName();
        return Component.translatable(key, experienceAmount, fuelAmount, fuel);
    }

    public record Measure(int xpWidth, int fuelWidth, boolean stacked) {
        public int width() {
            return stacked ? Math.max(xpWidth, fuelWidth)
                    : xpWidth + fuelWidth + (xpWidth * fuelWidth > 0 ? 8 : 0);
        }
        public int height() { return stacked ? 32 : 16; }
    }

    public Measure measure(int available, int xpText, int fuelText) {
        int xp = experienceAmount > 0 ? 16 + xpText : 0;
        int fuel = fuelAmount > 0 ? 18 + fuelText : 0;
        return new Measure(xp, fuel, xp > 0 && fuel > 0 && xp + fuel + 8 > available - 8);
    }

    public record Layout(Measure measure, Component xp, Component fuel, boolean shortFuel) {}

    public Layout layout(Font font, int width) {
        Component xp = Component.translatable("immersive_enchanting.cost.count", experienceAmount);
        Component fuel = Component.translatable("immersive_enchanting.cost.count", fuelAmount);
        var page = TableFocus.page();
        boolean shortFuel = state == State.QUOTED && page != null && page.fuelCount() < fuelAmount
                && net.minecraft.client.Minecraft.getInstance().player != null
                && !net.minecraft.client.Minecraft.getInstance().player.getAbilities().instabuild;
        if (shortFuel) fuel = fuel.copy().append(" !");
        return new Layout(measure(width, font.width(xp), font.width(fuel)), xp, fuel, shortFuel);
    }

    public int draw(GuiGraphics g, Font font, int cx, int y, int width, boolean darkInk) {
        return draw(g, font, cx, y, layout(font, width), darkInk);
    }

    int draw(GuiGraphics g, Font font, int cx, int y, Layout row, boolean darkInk) {
        int ink = darkInk ? 0xFF382719 : 0xFFF7E9C5;
        if (state == State.PENDING || free()) {
            Component text = description();
            g.drawString(font, text, cx - font.width(text) / 2, y + 4, ink, false);
            return y + 16;
        }
        Measure layout = row.measure();
        int x = cx - layout.width() / 2;
        if (experienceAmount > 0) {
            drawExperienceOrb(g, x, y + 2);
            g.drawString(font, row.xp(), x + 16, y + 4, ink, false);
            if (layout.stacked()) y += 16;
            else x += layout.xpWidth() + 8;
        }
        if (fuelAmount > 0) {
            ItemStack stack = TableFocus.fuelStack();
            g.renderItem(stack.isEmpty() ? Sprites.LAPIS : stack, x, y);
            g.drawString(font, row.fuel(), x + 18, y + 4, row.shortFuel() ? (darkInk ? 0xFF883332 : 0xFFFF9387) : ink, false);
        }
        return y + 16;
    }

    private static void drawExperienceOrb(GuiGraphics g, int x, int y) {
        g.fill(x + 3, y, x + 9, y + 12, 0xFF193D16);
        g.fill(x + 1, y + 1, x + 11, y + 11, 0xFF193D16);
        g.fill(x, y + 3, x + 12, y + 9, 0xFF193D16);
        g.fill(x + 3, y + 1, x + 9, y + 11, 0xFF5DAB25);
        g.fill(x + 1, y + 3, x + 11, y + 9, 0xFF5DAB25);
        g.fill(x + 3, y + 2, x + 9, y + 8, 0xFFB1EC36);
        g.fill(x + 3, y + 3, x + 6, y + 6, 0xFFF5FF92);
    }
}
