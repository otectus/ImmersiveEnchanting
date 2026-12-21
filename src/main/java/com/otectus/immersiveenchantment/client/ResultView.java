package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import com.otectus.immersiveenchantment.ritual.ScoreResult;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.List;

/** What the receipt and result panel show: the band, the score, actual bound entries, costs and seed status. */
public record ResultView(OutcomeBand band, double score, double accuracy, int perfect, int good, int graze, int miss,
                         int longestCombo, boolean abandoned, boolean practice, List<Line> lines, int xpLevels,
                         int xpPoints, int lapis, boolean seedAdvanced, int boundCount, long shownAtMs) {

    public enum Fate { KEPT, WEAKENED, LOST }

    public record Line(Component name, Fate fate, int fromLevel, int toLevel, ResourceLocation id) {}

    public static ResultView of(RitualResolvedS2C msg) {
        List<Line> lines = new ArrayList<>();
        for (RitualResolvedS2C.Entry planned : msg.planned()) {
            RitualResolvedS2C.Entry bound = null;
            for (RitualResolvedS2C.Entry b : msg.bound()) {
                if (b.planIndex() == planned.planIndex()) {
                    bound = b;
                    break;
                }
            }
            Fate fate = bound == null ? Fate.LOST : bound.level() < planned.level() ? Fate.WEAKENED : Fate.KEPT;
            lines.add(new Line(name(planned.id(), planned.level()), fate, planned.level(), bound == null ? 0 : bound.level(), planned.id()));
        }
        return new ResultView(msg.band(), msg.score(), msg.accuracy(), msg.perfect(), msg.good(), msg.graze(), msg.miss(),
                msg.longestCombo(), msg.abandoned(), false, List.copyOf(lines), msg.xpLevels(), msg.xpPoints(), msg.lapis(),
                msg.seedAdvanced(), msg.bound().size(), System.currentTimeMillis());
    }

    public static ResultView practice(OutcomeBand band, ScoreResult score) {
        return new ResultView(band, score.finalScore(), score.accuracy(), score.perfect(), score.good(), score.graze(), score.miss(),
                score.longestCombo(), false, true, List.of(), 0, 0, 0, false, band.isFailure() ? 0 : 1, System.currentTimeMillis());
    }

    /** True if the authoritative server application bound at least one enchantment (or practice succeeded). */
    public boolean boundAnything() {
        return boundCount > 0;
    }

    public static Component name(ResourceLocation id, int level) {
        Enchantment enchantment = BuiltInRegistries.ENCHANTMENT.get(id);
        if (enchantment == null) return Component.literal(id + " " + level);
        return enchantment.getFullname(level);
    }

    public long ageMs() {
        return System.currentTimeMillis() - shownAtMs;
    }
}
