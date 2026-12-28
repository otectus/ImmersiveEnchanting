package com.otectus.immersiveenchantment.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.render.RitualRenderer;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.registry.ModSounds;
import com.otectus.immersiveenchantment.ritual.DifficultyTier;
import com.otectus.immersiveenchantment.ritual.InputRecord;
import com.otectus.immersiveenchantment.ritual.OutcomeRules;
import com.otectus.immersiveenchantment.ritual.ParamsResolver;
import com.otectus.immersiveenchantment.ritual.PatternGenerator;
import com.otectus.immersiveenchantment.ritual.PatternSetDef;
import com.otectus.immersiveenchantment.ritual.RitualParams;
import com.otectus.immersiveenchantment.ritual.ScoreResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Practice rituals ({@code /ritualpractice [tier]}): the real overlay, patterns and scoring with the built-in pattern
 * set, played locally. Nothing is sent to the server and nothing is enchanted or charged.
 */
public final class RitualPracticeScreen extends Screen {
    private static boolean open;
    private final int tier;
    private ClientRitual ritual;
    private ResultView result;

    public RitualPracticeScreen(int tier) {
        super(Component.translatable("immersive_enchanting.practice.title"));
        this.tier = Math.max(0, Math.min(5, tier));
    }

    public static boolean isOpen() {
        return open;
    }

    @Override
    protected void init() {
        open = true;
        if (ritual == null && result == null) begin();
    }

    private void begin() {
        DifficultyTier t = DifficultyTier.byIndex(tier);
        double score = (t.lowScore() + t.highScore()) / 2.0;
        ParamsResolver.Tuning tuning = new ParamsResolver.Tuning(1.0, 1.0, 1.0,
                Math.min(1.25, ClientConfig.get(ClientConfig.TIMING_ASSIST)), 96, 25.0);
        RitualParams params = ParamsResolver.resolve(PatternSetDef.DEFAULT, score, tuning, ParamsResolver.Shaping.NONE);
        long seed = System.nanoTime();
        result = null;
        ritual = new ClientRitual(params, PatternGenerator.generate(params, seed), ImmersiveEnchantment.id("arcane"), null, -1, new ClientRitual.Host() {
            @Override
            public void sendInputs(int sequence, List<InputRecord> inputs, boolean complete) {
            }

            @Override
            public void cancel() {
                onClose();
            }

            @Override
            public void finished(ClientRitual finished, ScoreResult local) {
                result = ResultView.practice(OutcomeRules.DEFAULT.band(local.finalScore()), local);
                RitualSounds.result(result.band());
            }
        });
        RitualSounds.play(ModSounds.RITUAL_BEGIN.get(), 1.0F);
    }

    /** For automated checks: the ritual being practised, or null once it has finished. */
    public ClientRitual ritual() {
        return result == null ? ritual : null;
    }

    public ResultView result() {
        return result;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        if (result != null) {
            RitualRenderer.renderResult(g, result, width, height);
        } else if (ritual != null) {
            ritual.update();
            if (result == null) RitualRenderer.renderRitual(g, ritual, width, height, false);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (result != null || ritual == null || ritual.inCountIn() || ritual.escArmedUntilMs > ritual.nowMs()) onClose();
            else ritual.escArmedUntilMs = ritual.nowMs() + 3000;
            return true;
        }
        if (result != null) {
            if (result.ageMs() > 600) begin();
            return true;
        }
        if (ritual != null) ritual.press(RitualKeyMappings.laneForKey(keyCode, scanCode, ritual.pattern.anchors()));
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (ritual != null && result == null) ritual.release(RitualKeyMappings.laneForKey(keyCode, scanCode, ritual.pattern.anchors()));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (result != null) {
            if (result.ageMs() > 600) begin();
            return true;
        }
        if (ritual != null) ritual.press(RitualKeyMappings.laneForMouse(button, ritual.pattern.anchors()));
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (ritual != null && result == null) ritual.release(RitualKeyMappings.laneForMouse(button, ritual.pattern.anchors()));
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        open = false;
    }

    /** Registers {@code /ritualpractice [tier]}. */
    @EventBusSubscriber(modid = ImmersiveEnchantment.MOD_ID, value = Dist.CLIENT)
    public static final class Command {
        @SubscribeEvent
        public static void register(RegisterClientCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("ritualpractice")
                    .executes(c -> openLater(2))
                    .then(Commands.argument("tier", IntegerArgumentType.integer(0, 5))
                            .executes(c -> openLater(IntegerArgumentType.getInteger(c, "tier")))));
        }

        private static int openLater(int tier) {
            Minecraft mc = Minecraft.getInstance();
            mc.tell(() -> {
                if (ClientRitualController.isActive()) return;
                net.minecraft.core.BlockPos nearby = findNearbyTable(mc);
                if (nearby != null && com.otectus.immersiveenchantment.client.table.TableFocus.tryStartWorldPractice(tier, nearby)) {
                    return;
                }
                mc.setScreen(new RitualPracticeScreen(tier));
            });
            return 1;
        }

        private static net.minecraft.core.BlockPos findNearbyTable(Minecraft mc) {
            if (mc.level == null || mc.player == null) return null;
            if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bhr
                    && bhr.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && mc.level.getBlockState(bhr.getBlockPos()).getBlock() instanceof net.minecraft.world.level.block.EnchantingTableBlock) {
                return bhr.getBlockPos();
            }
            net.minecraft.core.BlockPos origin = mc.player.blockPosition();
            net.minecraft.core.BlockPos best = null;
            double bestDist = 20.25; // 4.5 blocks
            for (int dx = -4; dx <= 4; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        net.minecraft.core.BlockPos p = origin.offset(dx, dy, dz);
                        if (!(mc.level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.EnchantingTableBlock)) continue;
                        double d = mc.player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
                        if (d < bestDist) {
                            bestDist = d;
                            best = p;
                        }
                    }
                }
            }
            return best;
        }

        private Command() {}
    }
}
