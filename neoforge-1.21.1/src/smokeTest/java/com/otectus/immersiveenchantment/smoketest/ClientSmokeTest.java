package com.otectus.immersiveenchantment.smoketest;

import com.google.gson.GsonBuilder;
import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchantment.client.ClientRitual;
import com.otectus.immersiveenchantment.client.ClientRitualController;
import com.otectus.immersiveenchantment.client.OfferPreview;
import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.client.RitualKeyMappings;
import com.otectus.immersiveenchantment.client.RitualPracticeScreen;
import com.otectus.immersiveenchantment.client.render.table.BookPageLayout;
import com.otectus.immersiveenchantment.client.render.table.ItemReactionRenderer;
import com.otectus.immersiveenchantment.client.table.TableCamera;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.client.table.TableProjector;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import com.otectus.immersiveenchantment.ritual.Autoplay;
import com.otectus.immersiveenchantment.ritual.RitualEvent;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import com.otectus.immersiveenchantment.client.render.table.TableHudOverlay;
import com.otectus.immersiveenchantment.client.render.table.TableSceneRenderer;
import com.otectus.immersiveenchantment.ritual.InputRecord;
import com.otectus.immersiveenchantment.ritual.Judgement;
import com.otectus.immersiveenchantment.session.RitualSessionManager;
import com.otectus.immersiveenchantment.table.TableFrame;
import com.otectus.immersiveenchantment.table.TableGeometry;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Automated end-to-end client smoke test covering:
 * <ol>
 *   <li>Default Living Grimoire hands-on loop (AUTO mode): real hotbar placement through projected 3D cradle and
 *       fuel sockets, bookmark selection + separate seal press, overhead camera pan before timing starts, world-space
 *       rhythm play, item reaction strike captures, retrieval, consecutive second item without closing, reduced motion,
 *       low ceiling, local world-table rehearsal, and clean camera/HUD release.</li>
 *   <li>Retained classic screen-mode tour (SCREEN mode): vanilla/modded screen interception, radial, classic lanes,
 *       silent failure + held-key-repeat guard, count-in free cancel, practice and accessibility modes.</li>
 * </ol>
 */
@EventBusSubscriber(modid = SmokeTestAgent.MOD_ID, value = Dist.CLIENT)
public final class ClientSmokeTest {
    private static final String OUTPUT = System.getProperty(SmokeTestAgent.OUTPUT_PROPERTY);
    /** Which integration should own the table: empty for vanilla, or "apotheosis" / "easymagic" in compat runs. */
    private static final String EXPECT = System.getProperty("immersive_enchanting.smoketest.expect", "").trim();
    private static final Map<String, Object> checks = new LinkedHashMap<>();
    private static final Map<String, Object> server = new ConcurrentHashMap<>();
    private static final long START = Util.getMillis();

    private static final List<Step> steps = new ArrayList<>();
    private static int stepIndex;
    private static int stepTicks;
    private static int titleTicks;
    private static boolean worldRequested;
    private static boolean finished;
    private static Integer originalGuiScale;
    private static Boolean originalVsync;
    private static Integer originalFrameLimit;
    private static Boolean originalPauseOnLostFocus;
    private static BlockPos table;

    /** Frame time profiling samples (ms) for idle vs Living Grimoire active. */
    private static final List<Double> idleFrameMs = new ArrayList<>();
    private static final List<Double> activeFrameMs = new ArrayList<>();
    private static long lastRenderNanos;
    private static boolean samplingIdle;
    private static boolean samplingActive;

    /** Inputs the autoplayer still has to deliver, relative to the target ritual's clock. */
    private static List<InputRecord> script = List.of();
    private static int scriptIndex;
    private static ClientRitual scripted;

    private record Step(String name, int timeoutTicks, Predicate<Minecraft> action) {}

    static {
        if (Boolean.getBoolean("immersive_enchanting.smoketest.multiplayer")) multiplayer();
        else plan();
    }

    private static void step(String name, int timeoutTicks, Predicate<Minecraft> action) {
        steps.add(new Step(name, timeoutTicks, action));
    }

    /** One-shot action followed by a fixed wait. */
    private static void act(String name, int waitTicks, java.util.function.Consumer<Minecraft> action) {
        steps.add(new Step(name, waitTicks + 5, mc -> {
            if (stepTicks == 0) action.accept(mc);
            return stepTicks >= waitTicks;
        }));
    }

    /** Sets up a deterministic visual state on tick 0, allows OpenGL to render 3 ticks, then grabs a screenshot. */
    private static void strikeShot(String name, String shotName, java.util.function.Consumer<Minecraft> setup) {
        steps.add(new Step(name, 15, mc -> {
            if (stepTicks == 0) setup.accept(mc);
            if (stepTicks == 3) shot(mc, shotName);
            return stepTicks >= 5;
        }));
    }

    /** Dedicated fixture: the harness places the station, sword and lapis before raising the level to 60. */
    private static void multiplayer() {
        table = new BlockPos(0, 80, 0);
        step("multiplayer fixture", 900, mc -> mc.player.experienceLevel == 60
                && mc.level.getBlockState(table).is(Blocks.ENCHANTING_TABLE) && mc.screen == null);
        act("use table", 10, mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false)));
        step("server table", 150, mc -> TableFocus.isOwned() && TableCamera.mode() == TableCamera.Mode.WORKING);
        act("sword", 10, mc -> {
            if (TableFocus.targetStack().isEmpty()) {
                key(mc, GLFW.GLFW_KEY_1, true);
                clickProjected(mc, cradleWorld(mc), 0);
            }
        });
        act("lapis", 10, mc -> {
            key(mc, GLFW.GLFW_KEY_3, true);
            clickProjected(mc, socketsWorld(mc), 0);
        });
        step("quote", 100, mc -> TableFocus.page() != null && TableFocus.page().fuelCount() == 3);
        act("bookmark", 5, mc -> clickProjected(mc, bookmarkWorld(mc, 0), 0));
        act("seal", 5, mc -> {
            shot(mc, "smoketest_multiplayer_quote");
            clickProjected(mc, sealWorld(mc), 0);
        });
        step("play", 200, mc -> ClientRitualController.isPlaying());
        act("paid trace", 5, mc -> {
            var ritual = ClientRitualController.ritual();
            autoplay(ritual, Autoplay.perfect(ritual.pattern));
        });
        step("receipt", 900, mc -> ClientRitualController.phase() == ClientRitualController.Phase.RESULT);
        act("settled", 20, mc -> {});
        act("collect", 15, mc -> {
            var result = TableFocus.activeReceipt();
            checks.put("paid", result.boundAnything() && result.xpLevels() == 1 && result.lapis() == 1
                    && mc.player.experienceLevel == 59 && TableFocus.fuelStack().getCount() == 2);
            shot(mc, "smoketest_multiplayer_receipt");
            clickProjected(mc, cradleWorld(mc), 0);
        });
        act("exit", 14, mc -> {
            checks.put("collected", TableFocus.targetStack().isEmpty() && !TableFocus.isPendingTransfer());
            key(mc, GLFW.GLFW_KEY_ESCAPE, true);
        });
        act("rehearse", 6, mc -> checks.put("rehearsal", TableFocus.tryStartWorldPractice(2, table)));
        step("local play", 150, mc -> TableFocus.activeRitual() != null);
        act("local trace", 5, mc -> {
            var ritual = TableFocus.activeRitual();
            autoplay(ritual, Autoplay.perfect(ritual.pattern));
        });
        step("local receipt", 900, mc -> TableFocus.activeReceipt() != null);
        act("practice settled", 18, mc -> {});
        act("verify practice", 5, mc -> {
            var receipt = TableFocus.activeReceipt();
            checks.put("free", receipt.practice() && receipt.xpLevels() == 0 && receipt.lapis() == 0 && mc.player.experienceLevel == 59);
            shot(mc, "smoketest_multiplayer_practice");
            key(mc, GLFW.GLFW_KEY_ESCAPE, true);
        });
    }

    private static java.util.concurrent.CompletableFuture<Void> packReload;

    private static void plan() {
        act("stage", 20, ClientSmokeTest::stageWorld);
        if (Boolean.getBoolean("immersive_enchanting.smoketest.pack")) {
            act("reload pack", 5, mc -> packReload = mc.reloadResourcePacks());
            step("reloaded", 400, mc -> packReload.isDone());
            act("verify old override", 4, mc -> checks.put("old_pack_reload", !packReload.isCompletedExceptionally()
                    && "Inspect".equals(net.minecraft.network.chat.Component.translatable("immersive_enchanting.table.button.read").getString())));
        }
        if (Boolean.getBoolean("immersive_enchanting.smoketest.reduced")) {
            act("reduce motion", 5, mc -> ClientConfig.REDUCED_MOTION.set(true));
        }

        // =========================================================================
        // PART 1: DEFAULT LIVING GRIMOIRE HANDS-ON TOUR (AUTO MODE, REAL UI INPUT)
        // =========================================================================
        act("sample idle frames", 25, mc -> {
            samplingIdle = true;
            samplingActive = false;
        });
        act("stop idle sample & stage hotbar", 6, mc -> {
            samplingIdle = false;
            server(s -> {
                ServerPlayer p = player(s);
                p.getInventory().clearContent();
                p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
                p.getInventory().setItem(1, new ItemStack(Items.BOOK));
                p.getInventory().setItem(2, new ItemStack(Items.LAPIS_LAZULI, 16));
                p.getInventory().selected = 4; // empty hand so open starts clean without auto-placing
                p.setExperienceLevels(60);
            });
        });

        act("open grimoire table", 6, ClientSmokeTest::openTableBlock);
        step("grimoire attached", 120, mc -> TableFocus.isOwned() && TableFocus.stage() == TableFocus.Stage.WORKING
                && TableProjector.isValid() && TableCamera.mode() == TableCamera.Mode.WORKING);
        act("check grimoire attach", 4, mc -> {
            checks.put("grimoire_attached_by_default", TableFocus.isOwned());
            checks.put("grimoire_camera_active", TableCamera.isOverriding());
            checks.put("grimoire_projector_valid", TableProjector.isValid());
            shot(mc, "smoketest_grimoire_open");
        });

        step("empty pages ready", 80, mc -> TableSceneRenderer.pagesReady() && TableFocus.page() != null);
        act("settle empty", 6, mc -> shot(mc, "smoketest_grimoire_empty"));
        // 1A. Real hands-on item placement: select hotbar slot 0 (key '1') -> click projected 3D cradle!
        act("select sword hotbar 1", 4, mc -> key(mc, GLFW.GLFW_KEY_1, true));
        act("click projected cradle to place sword", 12, mc -> clickProjected(mc, cradleWorld(mc), 0));
        step("sword placed on server", 60, mc -> menu(mc) != null && menu(mc).getSlot(0).getItem().is(Items.DIAMOND_SWORD));
        act("verify sword placed", 4, mc -> checks.put("grimoire_hands_on_place_sword",
                menu(mc) != null && menu(mc).getSlot(0).getItem().is(Items.DIAMOND_SWORD)));

        act("inspect unfunded", 5, mc -> clickProjected(mc, bookmarkWorld(mc, 2), 0));
        act("unfunded frame", 2, mc -> shot(mc, "smoketest_grimoire_unfunded"));
        // 1B. Real hands-on fuel seating: select hotbar slot 2 (key '3') -> click projected 3D fuel sockets!
        act("select lapis hotbar 3", 4, mc -> key(mc, GLFW.GLFW_KEY_3, true));
        act("click projected sockets to seat 3 lapis", 12, mc -> clickProjected(mc, socketsWorld(mc), 0));
        step("3 lapis seated", 60, mc -> menu(mc) != null && menu(mc).getSlot(1).getItem().getCount() == 3
                && TableFocus.page() != null && TableFocus.page().targetPresent()
                && TableFocus.page().offers().get(2).displayedRequirement() > 0);
        act("verify 3 lapis seated", 4, mc -> checks.put("grimoire_hands_on_seat_3_lapis",
                menu(mc) != null && menu(mc).getSlot(1).getItem().getCount() == 3));

        // 1C. Two-step selection: click projected 3D bookmark III -> verify NO start yet!
        act("click projected bookmark III", 10, mc -> clickProjected(mc, bookmarkWorld(mc, 2), 0));
        act("verify bookmark locked without starting", 6, mc -> {
            var offer = TableFocus.selectedOfferEntry();
            if (EXPECT.isEmpty()) {
                checks.put("quote_30_3_3", offer != null && offer.displayedRequirement() == 30
                        && offer.xpLevelsCost() == 3 && offer.fuelCost() == 3);
            }
            checks.put("offer_description_includes_threshold", com.otectus.immersiveenchantment.client.render.table.GrimoirePages.describe(offer)
                    .getString().contains(Integer.toString(offer.displayedRequirement())));
            checks.put("grimoire_bookmark_selected", TableFocus.selectedOffer() == 2);
            checks.put("grimoire_bookmark_did_not_auto_start", ClientRitualController.phase() == ClientRitualController.Phase.IDLE
                    && TableFocus.stage() == TableFocus.Stage.WORKING);
            if (EXPECT.equals("apotheosis")) {
                checks.put("grimoire_apoth_stats_visible", TableFocus.page() != null && TableFocus.page().stats() != null);
            } else if (EXPECT.equals("easymagic")) {
                checks.put("grimoire_easymagic_reroll_exposed", TableFocus.page() != null && !TableFocus.page().extraActions().isEmpty());
            }
            shot(mc, "smoketest_grimoire_selected");
        });

        act("read enlarged", 5, mc -> key(mc, GLFW.GLFW_KEY_M, true));
        act("reading frame", 2, mc -> shot(mc, "smoketest_grimoire_read"));
        act("return to book", 4, mc -> key(mc, GLFW.GLFW_KEY_M, true));

        // 1D. Deterministic peak-frame item-strike pixel captures on the real resting sword (locked noon lighting).
        // Set pulse on tick 0, let OpenGL render at least 3 frames with the pulse active, then capture on tick 3!
        strikeShot("capture strike idle", "smoketest_strike_idle", mc -> {
            ItemReactionRenderer.state().reset();
            TableFrame f = TableFocus.frame();
            if (f != null) {
                double[] lo = TableProjector.project(f.worldPoint(TableGeometry.TARGET_WORK_CENTER.add(-4.2, 0.0, -1.8)));
                double[] hi = TableProjector.project(f.worldPoint(TableGeometry.TARGET_WORK_CENTER.add(4.2, 0.0, 1.8)));
                if (lo != null && hi != null) {
                    double s = mc.getWindow().getGuiScale();
                    checks.put("strike_sword_bbox_px", List.of(
                            Math.round(Math.min(lo[0], hi[0]) * s),
                            Math.round(Math.min(lo[1], hi[1]) * s),
                            Math.round(Math.max(lo[0], hi[0]) * s),
                            Math.round(Math.max(lo[1], hi[1]) * s)));
                }
            }
        });
        strikeShot("capture strike perfect", "smoketest_strike_perfect", mc -> {
            ItemReactionRenderer.state().reset();
            ItemReactionRenderer.state().ingest(new ClientRitual.ReactionEvent(99, 1, 0, 1, 1, Judgement.PERFECT,
                    ClientRitual.ReactionKind.HIT, -15L, -15L, 0), 4);
        });
        strikeShot("capture strike good", "smoketest_strike_good", mc -> {
            ItemReactionRenderer.state().reset();
            ItemReactionRenderer.state().ingest(new ClientRitual.ReactionEvent(99, 2, 1, 1, 1, Judgement.GOOD,
                    ClientRitual.ReactionKind.HIT, -15L, -15L, 90), 4);
        });
        strikeShot("capture strike graze", "smoketest_strike_graze", mc -> {
            ItemReactionRenderer.state().reset();
            ItemReactionRenderer.state().ingest(new ClientRitual.ReactionEvent(99, 3, 2, 1, 1, Judgement.GRAZE,
                    ClientRitual.ReactionKind.HIT, -15L, -15L, 140), 4);
        });
        strikeShot("capture strike miss", "smoketest_strike_miss", mc -> {
            ItemReactionRenderer.state().reset();
            ItemReactionRenderer.state().ingest(new ClientRitual.ReactionEvent(99, 4, 3, 1, 0, Judgement.MISS,
                    ClientRitual.ReactionKind.MISS, -15L, -15L, 155), 4);
        });
        strikeShot("capture strike chord", "smoketest_strike_chord", mc -> {
            ItemReactionRenderer.state().reset();
            ItemReactionRenderer.state().ingest(new ClientRitual.ReactionEvent(99, 5, 4, (1 << 0) | (1 << 3), (1 << 0) | (1 << 3), Judgement.PERFECT,
                    ClientRitual.ReactionKind.HIT, -15L, -15L, 20), 4);
        });
        act("reset strike capture state", 2, mc -> ItemReactionRenderer.state().reset());

        // 1E. Fresh click on projected 3D embossed seal -> overhead camera pan -> real world rhythm play!
        act("remember grimoire costs", 2, mc -> remember("grimoire"));
        act("click projected seal", 4, mc -> {
            samplingActive = true;
            clickProjected(mc, sealWorld(mc), 0);
        });
        step("grimoire moving and starting", 160, mc -> ClientRitualController.phase() == ClientRitualController.Phase.PLAYING);
        act("capture grimoire play", 2, mc -> {
            ClientRitual r = ClientRitualController.ritual();
            r.releaseOnFocusLoss = false;
            checks.put("grimoire_camera_frozen_during_play", TableCamera.isPlayingFrozen() && TableCamera.isOverriding());
            checks.put("grimoire_anchors_valid", r.pattern.anchors() == 3 || r.pattern.anchors() == 4);
            server(s -> RitualSessionManager.get(player(s)).ifPresent(session -> {
                server.put("grimoire_plan", map(session.snapshot().plannedEnchantments()));
                server.put("grimoire_adapter", session.adapterId().toString());
                server.put("grimoire_price", session.snapshot().cost().lapis());
            }));
            autoplay(r, Autoplay.perfect(r.pattern));
        });
        step("grimoire count-in", 200, mc -> ritualAt(0.0) && ClientRitualController.ritual().nowMs() > ClientRitualController.ritual().pattern.countInMs() * 0.55);
        act("shot grimoire countin", 2, mc -> shot(mc, "smoketest_grimoire_countin"));
        step("grimoire mid play", 600, mc -> ritualAt(0.45));
        act("shot grimoire play", 2, mc -> shot(mc, "smoketest_grimoire_play"));
        step("grimoire result", 900, mc -> ClientRitualController.phase() == ClientRitualController.Phase.RESULT);
        step("receipt pages ready", 80, mc -> TableSceneRenderer.pagesReady() && TableFocus.activeReceipt() != null
                && TableFocus.stage() == TableFocus.Stage.READING && TableFocus.activeReceipt().ageMs() >= 700);
        act("shot grimoire receipt", 18, mc -> {
            samplingActive = false;
            shot(mc, "smoketest_grimoire_receipt");
        });
        verify("grimoire", true);

        // 1F. Direct retrieval after 600 ms guard -> click projected cradle to take enchanted sword!
        act("retrieve enchanted sword from cradle", 18, mc -> clickProjected(mc, cradleWorld(mc), 0));
        step("sword retrieved", 80, mc -> menu(mc) != null && menu(mc).getSlot(0).getItem().isEmpty()
                && TableFocus.stage() == TableFocus.Stage.WORKING);
        act("verify retrieval", 4, mc -> checks.put("grimoire_direct_retrieval",
                menu(mc) != null && menu(mc).getSlot(0).getItem().isEmpty()));

        // 1G. Consecutive second enchantment setup WITHOUT closing the table (place book from hotbar slot 1)!
        act("select book hotbar 2", 4, mc -> key(mc, GLFW.GLFW_KEY_2, true));
        act("place second item without closing", 14, mc -> clickProjected(mc, cradleWorld(mc), 0));
        step("second item placed", 60, mc -> menu(mc) != null && menu(mc).getSlot(0).getItem().is(Items.BOOK)
                && TableFocus.page() != null && TableFocus.page().targetPresent());
        act("verify consecutive setup", 4, mc -> {
            checks.put("grimoire_second_setup_without_closing",
                    menu(mc) != null && menu(mc).getSlot(0).getItem().is(Items.BOOK));
            checks.put("second_item_neutral", TableFocus.selectedOfferEntry() == null && TableFocus.activeReceipt() == null);
            shot(mc, "smoketest_grimoire_second_item");
        });

        if (EXPECT.isEmpty()) {
            act("select remaining fuel", 4, mc -> key(mc, GLFW.GLFW_KEY_3, true));
            act("seat remaining fuel", 12, mc -> clickProjected(mc, socketsWorld(mc), 0));
            step("second item funded", 80, mc -> TableFocus.page().fuelCount() == 3);
            act("select first book offer", 6, mc -> clickProjected(mc, bookmarkWorld(mc, 0), 0));
            act("seal book", 6, mc -> clickProjected(mc, sealWorld(mc), 0));
            step("silent book playing", 160, mc -> ClientRitualController.isPlaying());
            step("silent book receipt", 1000, mc -> TableFocus.stage() == TableFocus.Stage.READING
                    && TableSceneRenderer.pagesReady() && TableFocus.activeReceipt().ageMs() >= 700);
            act("failed receipt", 6, mc -> {
                var failed = TableFocus.activeReceipt();
                checks.put("grimoire_failure_debit", failed.band().isFailure() && failed.xpLevels() == 1
                        && failed.lapis() == 1 && !failed.boundAnything() && TableFocus.fuelStack().getCount() == 2);
                shot(mc, "smoketest_grimoire_failed");
            });
            act("return from failure", 6, mc -> key(mc, GLFW.GLFW_KEY_ESCAPE, true));
        }
        // 1H. Close table cleanly -> verify full camera & focus restoration!
        act("close grimoire table", 14, mc -> key(mc, GLFW.GLFW_KEY_ESCAPE, true));
        step("grimoire closed", 60, mc -> mc.screen == null && !TableFocus.isOwned() && !TableCamera.isOverriding());
        act("verify grimoire cleanup", 4, mc -> checks.put("grimoire_clean_camera_restore",
                !TableFocus.isOwned() && !TableCamera.isOverriding()));

        // 1I. Reduced-motion world table capture!
        act("enable reduced motion & reopen", 8, mc -> {
            ClientConfig.REDUCED_MOTION.set(true);
            openTableBlock(mc);
        });
        step("reduced motion attached", 80, mc -> TableFocus.isOwned() && TableCamera.mode() == TableCamera.Mode.WORKING);
        act("shot reduced motion & close", 10, mc -> {
            checks.put("grimoire_reduced_motion_works", TableFocus.isOwned());
            shot(mc, "smoketest_grimoire_reduced_motion");
        });
        act("close reduced", 5, mc -> {
            mc.player.closeContainer();
            ClientConfig.REDUCED_MOTION.set(Boolean.getBoolean("immersive_enchanting.smoketest.reduced"));
        });
        step("reduced motion closed", 60, mc -> mc.screen == null);

        // 1J. Low-ceiling test (solid ceiling 2 blocks above table -> compact rig or clean fallback, never clips!).
        act("build low ceiling & open", 10, mc -> {
            server(s -> {
                ServerLevel lv = s.overworld();
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    lv.setBlockAndUpdate(table.offset(dx, 2, dz), Blocks.STONE.defaultBlockState());
                }
            });
        });
        act("open under low ceiling", 10, ClientSmokeTest::openTableBlock);
        act("verify low ceiling handled & clear ceiling", 12, mc -> {
            boolean handled = TableFocus.isOwned() || mc.screen instanceof EnchantmentScreen;
            checks.put("grimoire_low_ceiling_handled", handled);
            checks.put("grimoire_low_ceiling_rig", TableFocus.isOwned() ? String.valueOf(TableCamera.activeRigId()) : "screen_fallback");
            shot(mc, "smoketest_grimoire_low_ceiling");
            if (mc.player != null) mc.player.closeContainer();
            server(s -> {
                ServerLevel lv = s.overworld();
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                    lv.setBlockAndUpdate(table.offset(dx, 2, dz), Blocks.AIR.defaultBlockState());
                }
            });
        });
        step("low ceiling closed", 60, mc -> mc.screen == null);

        // 1K. Local world-table practice rehearsal (/ritualpractice 2 at the table, zero cost/mutation).
        act("start world practice", 8, mc -> {
            boolean started = TableFocus.tryStartWorldPractice(2, table);
            checks.put("grimoire_world_practice_started", started);
        });
        step("world practice playing", 120, mc -> TableFocus.isPracticeMode() && TableFocus.activeRitual() != null);
        act("autoplay world practice", 4, mc -> {
            ClientRitual r = TableFocus.activeRitual();
            if (r != null) autoplay(r, Autoplay.perfect(r.pattern));
        });
        step("world practice mid", 400, mc -> TableFocus.activeRitual() != null
                && TableFocus.activeRitual().nowMs() > TableFocus.activeRitual().pattern.endMs() * 0.45);
        act("shot world practice", 2, mc -> shot(mc, "smoketest_grimoire_world_practice"));
        if (EXPECT.isEmpty()) fixedStrikeTour();
        act("exit practice", 10, mc -> {
            key(mc, GLFW.GLFW_KEY_ESCAPE, true);
            key(mc, GLFW.GLFW_KEY_ESCAPE, true);
        });
        step("world practice closed", 60, mc -> mc.screen == null && !TableFocus.isPracticeMode());

        // Record frame-time profiling metrics.
        act("record perf stats", 2, mc -> {
            checks.put("perf_idle_median_ms", percentile(idleFrameMs, 0.50));
            checks.put("perf_idle_p95_ms", percentile(idleFrameMs, 0.95));
            checks.put("perf_grimoire_median_ms", percentile(activeFrameMs, 0.50));
            checks.put("perf_grimoire_p95_ms", percentile(activeFrameMs, 0.95));
        });

        // =========================================================================
        // PART 2: RETAINED SCREEN-MODE REGRESSION TOUR (EXPLICIT SCREEN MODE)
        // =========================================================================
        act("switch to screen mode & open table", 8, mc -> {
            ClientConfig.TABLE_PRESENTATION.set(ClientConfig.TablePresentation.SCREEN);
            openTableBlock(mc);
        });
        step("enchanting screen", 60, mc -> mc.screen instanceof EnchantmentScreen && !TableFocus.isOwned());

        // 1. A perfect ritual on the default radial layout.
        load(Items.DIAMOND_SWORD);
        step("offers and preview", 100, mc -> menu(mc) != null && menu(mc).costs[2] > 0 && OfferPreview.get(menu(mc).containerId) != null);
        act("hover offer 3", 12, mc -> hover(mc, 2));
        act("shot offers", 4, mc -> shot(mc, "smoketest_offers"));
        ritual("perfect", 2, true, 0.0, 0);
        step("result shown", 900, mc -> ClientRitualController.phase() == ClientRitualController.Phase.RESULT);
        act("settle perfect result", 4, mc -> {});
        act("shot perfect result", 14, mc -> shot(mc, "smoketest_result_perfect"));
        verify("perfect", true);
        act("dismiss", 16, mc -> key(mc, GLFW.GLFW_KEY_SPACE, true));

        // 2. A silent ritual: nothing pressed, so it shatters and charges the full price.
        load(Items.IRON_CHESTPLATE);
        step("offers 2", 100, mc -> ClientRitualController.phase() == ClientRitualController.Phase.IDLE && menu(mc).costs[1] > 0);
        ritual("silent", 1, false, 0.0, 0);
        step("result shown 2", 900, mc -> ClientRitualController.phase() == ClientRitualController.Phase.RESULT);
        act("hold space into result", 1, mc -> key(mc, GLFW.GLFW_KEY_SPACE, false));
        act("settle failed result", 4, mc -> {});
        act("shot failed result", 14, mc -> shot(mc, "smoketest_result_failed"));
        verify("silent", false);
        act("space auto-repeat", 2, mc -> key(mc, GLFW.GLFW_KEY_SPACE, false));
        act("result kept", 1, mc -> checks.put("result_survives_held_key_repeat",
                ClientRitualController.phase() == ClientRitualController.Phase.RESULT));
        act("release space", 2, mc -> keyUp(mc, GLFW.GLFW_KEY_SPACE));
        act("dismiss 2", 16, mc -> {
            key(mc, GLFW.GLFW_KEY_SPACE, true);
            checks.put("result_dismissed_by_fresh_press", ClientRitualController.phase() == ClientRitualController.Phase.IDLE);
        });

        // 3. A sloppy ritual on classic lanes.
        act("classic lanes", 2, mc -> ClientConfig.RITUAL_LAYOUT.set(ClientConfig.RitualLayout.CLASSIC_LANES));
        load(Items.BOW);
        step("offers 3", 100, mc -> ClientRitualController.phase() == ClientRitualController.Phase.IDLE && menu(mc).costs[2] > 0);
        ritual("sloppy", 2, true, 0.3, 70);
        step("result shown 3", 900, mc -> ClientRitualController.phase() == ClientRitualController.Phase.RESULT);
        act("settle partial result", 4, mc -> {});
        act("shot partial result", 14, mc -> shot(mc, "smoketest_result_sloppy"));
        verify("sloppy", false);
        act("dismiss 3", 16, mc -> {
            key(mc, GLFW.GLFW_KEY_SPACE, true);
            ClientConfig.RITUAL_LAYOUT.set(ClientConfig.RitualLayout.RADIAL);
        });

        // 4. Escape during the count-in: free.
        load(Items.GOLDEN_SWORD);
        step("offers 4", 100, mc -> ClientRitualController.phase() == ClientRitualController.Phase.IDLE && menu(mc).costs[0] > 0);
        act("remember costs", 2, mc -> remember("cancel"));
        act("click offer 1", 2, mc -> click(mc, 0));
        step("ritual starts 4", 100, mc -> ClientRitualController.phase() == ClientRitualController.Phase.PLAYING);
        act("escape", 30, mc -> key(mc, GLFW.GLFW_KEY_ESCAPE, true));
        act("verify cancel", 6, mc -> {
            snapshotServer("cancel_after");
            checks.put("cancel_back_to_idle", ClientRitualController.phase() == ClientRitualController.Phase.IDLE);
            checks.put("cancel_screen_still_open", mc.screen instanceof EnchantmentScreen);
        });
        act("verify cancel costs", 4, mc -> {
            checks.put("cancel_is_free", server.get("cancel_before_xp").equals(server.get("cancel_after_xp"))
                    && server.get("cancel_before_lapis").equals(server.get("cancel_after_lapis")));
            checks.put("cancel_item_untouched", ((Map<?, ?>) server.get("cancel_after_item")).isEmpty());
        });

        // 5. Screen practice at tier 5 + restore AUTO default before exit.
        act("close table", 10, mc -> mc.player.closeContainer());
        act("practice", 4, mc -> {
            originalGuiScale = mc.options.guiScale().get();
            mc.options.guiScale().set(3);
            mc.resizeDisplay();
            mc.setScreen(new RitualPracticeScreen(5));
        });
        act("practice autoplay", 2, mc -> {
            if (mc.screen instanceof RitualPracticeScreen p && p.ritual() != null) {
                autoplay(p.ritual(), Autoplay.perfect(p.ritual().pattern));
                checks.put("practice_tier5_holds", p.ritual().pattern.holdCount());
                checks.put("practice_tier5_chords", p.ritual().pattern.chordCount());
            }
        });
        step("practice mid", 600, mc -> mc.screen instanceof RitualPracticeScreen p && p.ritual() != null && p.ritual().nowMs() > p.ritual().pattern.endMs() * 0.42);
        act("shot practice", 4, mc -> {
            checks.put("practice_gui_scale_3", mc.getWindow().getGuiScale() == 3.0);
            shot(mc, "smoketest_practice");
        });
        step("practice done", 900, mc -> mc.screen instanceof RitualPracticeScreen p && p.result() != null);
        act("leave practice & restore AUTO", 6, mc -> {
            if (mc.screen instanceof RitualPracticeScreen p) checks.put("practice_band", p.result().band().id());
            key(mc, GLFW.GLFW_KEY_ESCAPE, true);
            mc.options.guiScale().set(originalGuiScale);
            mc.resizeDisplay();
            ClientConfig.TABLE_PRESENTATION.set(ClientConfig.TablePresentation.AUTO);
        });
        step("practice closed", 40, mc -> mc.screen == null);
    }

    // ---- projected 3D world-target click helpers -----------------------------------------------------------------

    private static Vec3 cradleWorld(Minecraft mc) {
        TableFrame f = TableFocus.frame();
        return f != null ? f.worldPoint(TableGeometry.TARGET_WORK_CENTER) : Vec3.ZERO;
    }

    private static Vec3 socketsWorld(Minecraft mc) {
        TableFrame f = TableFocus.frame();
        return f != null ? f.worldPoint(TableGeometry.SOCKET_GROUP_CENTER) : Vec3.ZERO;
    }

    private static Vec3 bookmarkWorld(Minecraft mc, int offer) {
        TableFrame f = TableFocus.frame();
        if (f == null) return Vec3.ZERO;
        double tiltRad = Math.toRadians(36.0);
        Vec3 pageUp = f.worldVector(0, Math.sin(tiltRad), -Math.cos(tiltRad));
        Vec3 pageRight = f.worldVector(1, 0, 0);
        double rowY = BookPageLayout.BOOKMARK_Y[offer];
        return f.worldPoint(TableGeometry.BOOK_WORK_CENTER).add(pageRight.scale(BookPageLayout.BOOKMARK_X)).add(pageUp.scale(rowY));
    }

    private static Vec3 sealWorld(Minecraft mc) {
        TableFrame f = TableFocus.frame();
        if (f == null) return Vec3.ZERO;
        double tiltRad = Math.toRadians(36.0);
        Vec3 pageUp = f.worldVector(0, Math.sin(tiltRad), -Math.cos(tiltRad));
        Vec3 pageRight = f.worldVector(1, 0, 0);
        return f.worldPoint(TableGeometry.BOOK_WORK_CENTER).add(pageRight.scale(BookPageLayout.SEAL_X)).add(pageUp.scale(BookPageLayout.SEAL_Y));
    }

    /** Projects a real 3D table landmark to GUI pixels and dispatches a genuine Forge mouse click + release! */
    private static void clickProjected(Minecraft mc, Vec3 worldTarget, int button) {
        Screen screen = mc.screen;
        if (screen == null) return;
        double[] gui = TableProjector.project(worldTarget);
        if (gui == null) {
            log("could not project world target " + worldTarget);
            return;
        }
        double x = gui[0], y = gui[1];
        if (!ClientHooks.onScreenMouseClickedPre(screen, x, y, button)) screen.mouseClicked(x, y, button);
        if (mc.screen == screen && !ClientHooks.onScreenMouseReleasedPre(screen, x, y, button)) {
            screen.mouseReleased(x, y, button);
        }
    }

    private static void openTableBlock(Minecraft mc) {
        server(s -> {
            ServerPlayer p = player(s);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false);
            s.overworld().getBlockState(table).useWithoutItem(s.overworld(), p, hit);
        });
    }

    private static double percentile(List<Double> samples, double q) {
        if (samples.isEmpty()) return -1.0;
        double[] arr = new double[samples.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = samples.get(i);
        Arrays.sort(arr);
        int idx = Math.min(arr.length - 1, Math.max(0, (int) Math.floor(arr.length * q)));
        return Math.round(arr[idx] * 100.0) / 100.0;
    }

    /** Puts {@code item} and a full stack of lapis on the open table, server side (used in Screen-mode tour). */
    private static void load(Item item) {
        act("load " + item, 10, mc -> server(s -> {
            ServerPlayer p = player(s);
            if (p.containerMenu instanceof EnchantmentMenu menu) {
                menu.getSlot(0).set(new ItemStack(item));
                menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 64));
                p.setExperienceLevels(60);
            }
        }));
    }

    private static void ritual(String label, int offer, boolean play, double missChance, int errorMs) {
        act("remember " + label, 2, mc -> remember(label));
        act("click " + label, 2, mc -> {
            click(mc, offer);
            checks.put(label + "_intercepted", ClientRitualController.phase() == ClientRitualController.Phase.REQUESTED);
        });
        step("playing " + label, 100, mc -> ClientRitualController.phase() == ClientRitualController.Phase.PLAYING);
        act("capture plan " + label, 2, mc -> {
            ClientRitual ritual = ClientRitualController.ritual();
            ritual.releaseOnFocusLoss = false;
            server(s -> RitualSessionManager.get(player(s)).ifPresent(session -> {
                server.put(label + "_plan", map(session.snapshot().plannedEnchantments()));
                server.put(label + "_adapter", session.adapterId().toString());
                server.put(label + "_price", session.snapshot().cost().lapis());
            }));
            checks.put(label + "_item_unchanged_while_playing", !menu(mc).getSlot(0).getItem().isEnchanted());
            if (play) autoplay(ritual, missChance > 0 ? Autoplay.play(ritual.pattern, missChance, errorMs, 99L) : Autoplay.perfect(ritual.pattern));
            checks.put(label + "_tier", ritual.params.tier());
            checks.put(label + "_runes", ritual.pattern.events().size());
        });
        if (label.equals("perfect")) {
            step("count-in", 200, mc -> ritualAt(0.0) && ClientRitualController.ritual().nowMs() > ClientRitualController.ritual().pattern.countInMs() * 0.55);
            act("shot count-in", 2, mc -> shot(mc, "smoketest_countin"));
        }
        step("mid " + label, 600, mc -> ritualAt(0.45));
        act("shot mid " + label, 2, mc -> shot(mc, "smoketest_" + (label.equals("sloppy") ? "lanes" : label.equals("silent") ? "silent" : "radial")));
    }

    private static boolean ritualAt(double fraction) {
        ClientRitual r = ClientRitualController.ritual();
        return r != null && ClientRitualController.phase() == ClientRitualController.Phase.PLAYING && r.nowMs() >= r.pattern.endMs() * fraction;
    }

    private static void remember(String label) {
        snapshotServer(label + "_before");
    }

    private static void snapshotServer(String prefix) {
        server(s -> {
            ServerPlayer p = player(s);
            server.put(prefix + "_xp", p.experienceLevel);
            server.put(prefix + "_xpvalue", p.experienceLevel + (double) p.experienceProgress);
            if (p.containerMenu instanceof EnchantmentMenu menu) {
                server.put(prefix + "_lapis", menu.getSlot(1).getItem().getCount());
                server.put(prefix + "_item", map(EnchantmentHelper.getEnchantmentsForCrafting(menu.getSlot(0).getItem())));
            }
        });
    }

    private static void verify(String label, boolean fullExpected) {
        act("snapshot " + label, 8, mc -> snapshotServer(label + "_after"));
        act("verify " + label, 2, mc -> evaluate(label, fullExpected));
    }

    private static void evaluate(String label, boolean fullExpected) {
        ResultView result = ClientRitualController.result();
        Map<?, ?> plan = (Map<?, ?>) server.get(label + "_plan");
        Map<?, ?> after = (Map<?, ?>) server.get(label + "_after_item");
        int xpBefore = (int) server.get(label + "_before_xp"), xpAfter = (int) server.get(label + "_after_xp");
        int lapisBefore = (int) server.get(label + "_before_lapis"), lapisAfter = (int) server.get(label + "_after_lapis");
        checks.put(label + "_band", result == null ? "none" : result.band().id());
        checks.put(label + "_score", result == null ? -1 : result.score());
        checks.put(label + "_plan", String.valueOf(plan));
        checks.put(label + "_bound", String.valueOf(after));
        if (result != null && ClientRitualController.localResult() != null) {
            checks.put(label + "_local_score_matches_server", ClientRitualController.localResult().finalScore() == result.score());
        }
        String expectedAdapter = ImmersiveEnchantment.MOD_ID + ":" + (EXPECT.isEmpty() ? "vanilla" : EXPECT);
        checks.put(label + "_adapter", server.get(label + "_adapter"));
        checks.put(label + "_owned_by_expected_adapter", expectedAdapter.equals(server.get(label + "_adapter")));
        checks.put(label + "_levels_charged", xpBefore - xpAfter);
        checks.put(label + "_lapis_charged", lapisBefore - lapisAfter);
        if (fullExpected) {
            checks.put(label + "_full_binding", result != null && result.band().grantsFull());
            checks.put(label + "_bound_exactly_the_plan", plan != null && plan.equals(after));
        } else if (label.equals("silent")) {
            checks.put(label + "_failed", result != null && result.band().isFailure());
            checks.put(label + "_nothing_bound", after != null && after.isEmpty());
        } else {
            boolean subset = plan != null && after != null;
            if (subset) {
                for (Map.Entry<?, ?> e : after.entrySet()) {
                    Object planned = plan.get(e.getKey());
                    subset &= planned != null && (int) e.getValue() <= (int) planned;
                }
            }
            checks.put(label + "_bound_subset_of_plan", subset);
        }
        int price = (int) server.getOrDefault(label + "_price", -1);
        boolean levelsCharged = EXPECT.equals("apotheosis")
                ? (double) server.get(label + "_after_xpvalue") < (double) server.get(label + "_before_xpvalue")
                : xpBefore - xpAfter == price;
        checks.put(label + "_charged_normal_price", lapisBefore - lapisAfter == price && levelsCharged);
    }

    private static Map<String, Integer> map(ItemEnchantments enchantments) {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (Object2IntMap.Entry<Holder<Enchantment>> e : enchantments.entrySet()) {
            ResourceLocation id = EnchantmentSupport.id(e.getKey());
            out.put(String.valueOf(id), e.getIntValue());
        }
        return out;
    }

    private static Map<String, Integer> map(List<EnchantmentInstance> list) {
        Map<String, Integer> out = new java.util.TreeMap<>();
        for (EnchantmentInstance e : list) {
            ResourceLocation id = EnchantmentSupport.id(e.enchantment);
            out.put(String.valueOf(id), e.level);
        }
        return out;
    }

    // ---- driving ----------------------------------------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderTick(RenderFrameEvent.Pre event) {
        if (OUTPUT == null || finished) return;
        // Deliver scheduled autoplay keys BEFORE EnchantmentScreenHooks.onRenderFrame advances the ritual clock.
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) pumpAutoplay(mc.screen);
        long now = System.nanoTime();
        if (lastRenderNanos != 0L) {
            double ms = (now - lastRenderNanos) / 1_000_000.0;
            if (ms > 0.1 && ms < 250.0) {
                if (samplingIdle && idleFrameMs.size() < 400) idleFrameMs.add(ms);
                else if (samplingActive && activeFrameMs.size() < 400) activeFrameMs.add(ms);
            }
        }
        lastRenderNanos = now;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (OUTPUT == null || finished) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.player == null || mc.level == null) {
                if (Boolean.getBoolean("immersive_enchanting.smoketest.multiplayer")) return;
                if (mc.screen instanceof TitleScreen && ++titleTicks == 1) {
                    originalVsync = mc.options.enableVsync().get();
                    originalFrameLimit = mc.options.framerateLimit().get();
                    originalPauseOnLostFocus = mc.options.pauseOnLostFocus;
                    mc.options.enableVsync().set(false);
                    mc.options.framerateLimit().set(120);
                    mc.options.pauseOnLostFocus = false;
                    mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                    mc.getToasts().clear();
                    sizeWindow(mc, 1280, 720);
                }
                if (mc.screen instanceof TitleScreen && titleTicks == 40 && !worldRequested) {
                    worldRequested = true;
                    createWorld(mc);
                }
                return;
            }
            if (StoreScreenshots.enabled()) {
                StoreScreenshots.tick(mc);
                return;
            }
            if (stepIndex >= steps.size()) {
                finish(mc, allPassed(), "complete");
                return;
            }
            Step step = steps.get(stepIndex);
            boolean done = step.action().test(mc);
            stepTicks++;
            if (done) {
                log("step done: " + step.name() + " (" + stepTicks + " ticks)");
                stepIndex++;
                stepTicks = 0;
            } else if (stepTicks > step.timeoutTicks()) {
                checks.put("timeout", step.name());
                checks.put("timeout_screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
                finish(mc, false, "timed out at " + step.name());
            }
        } catch (Exception e) {
            ImmersiveEnchantment.LOGGER.error("SMOKETEST failed at step {}", stepIndex < steps.size() ? steps.get(stepIndex).name() : "end", e);
            checks.put("agent_exception", e.toString());
            finish(mc, false, "agent exception");
        }
    }

    @SubscribeEvent(receiveCanceled = true)
    public static void onRenderPre(ScreenEvent.Render.Pre event) {
        pumpAutoplay(event.getScreen());
    }

    // Freeze only a local practice clock. The real engine, camera, input and render paths remain active.
    private static long chartTime;
    private static boolean diagnostics;
    private static com.mojang.blaze3d.platform.InputConstants.Key savedBinding;

    private static void practiceField(String name, Object value) {
        try {
            Field field = TableFocus.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(null, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void fixedStrikeTour() {
        act("install fixed chart", 6, mc -> {
            scripted = null;
            var source = TableFocus.activeRitual();
            var pattern = new RitualPattern(source.pattern.generatorVersion(), List.of(
                    RitualEvent.chord(0, 0, 3, 1500), RitualEvent.tap(1, 1, 2000),
                    RitualEvent.tap(2, 2, 2500), RitualEvent.tap(3, 3, 3000),
                    RitualEvent.tap(4, 0, 3500), RitualEvent.chord(5, 1, 3, 4000),
                    RitualEvent.tap(6, 2, 4750)), 1500, 4750, 250, 4);
            chartTime = 1000;
            ClientRitual fixed = new ClientRitual(source.params, pattern, source.theme, null, -1, new ClientRitual.Host() {
                public void sendInputs(int sequence, List<InputRecord> inputs, boolean complete) {}
                public void cancel() {}
                public void finished(ClientRitual ritual, com.otectus.immersiveenchantment.ritual.ScoreResult result) {}
            }, () -> chartTime);
            fixed.releaseOnFocusLoss = false;
            practiceField("practiceRitual", fixed);
            checks.put("fixed_four_lanes", source.params.anchors() == 4);
        });
        for (String item : List.of("empty", "sword", "glint", "large", "oversized")) {
            strikeShot("mask " + item, "smoketest_mask_" + item, mc -> {
                chartTime = 1000;
                ItemStack target = switch (item) {
                    case "empty" -> ItemStack.EMPTY;
                    case "large" -> new ItemStack(Items.TRIDENT);
                    case "oversized" -> new ItemStack(SmokeTestAgent.OVERSIZED.get());
                    default -> new ItemStack(Items.DIAMOND_SWORD);
                };
                if (item.equals("glint") && mc.level != null) {
                    target.enchant(mc.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                            .getHolderOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING), 3);
                }
                practiceField("practiceTarget", target);
            });
        }
        for (int time : new int[]{1499, 1500, 1501}) {
            strikeShot("chord contact " + time, "smoketest_contact_" + time, mc -> {
                chartTime = time;
                practiceField("practiceTarget", new ItemStack(Items.DIAMOND_SWORD));
            });
        }
        strikeShot("diagnostics", "smoketest_alignment", mc -> {
            diagnostics = true;
            var field = TableHudOverlay.activeLayout();
            checks.put("gui_scale", mc.getWindow().getGuiScale());
            checks.put("rig", TableCamera.activeRigId());
            for (int i = 0; i < 4; i++) {
                checks.put("strike_" + i, field.anchor(i));
                checks.put("key_" + i, field.keyLabel(i));
            }
        });
        act("clean overlay", 2, mc -> diagnostics = false);
        for (int[] size : new int[][]{{854,480}, {1920,1080}, {2560,1080}, {1280,720}}) {
            act("resize", 8, mc -> sizeWindow(mc, size[0], size[1]));
            act("resize frame", 2, mc -> shot(mc, "smoketest_resize_" + size[0]));
        }
        strikeShot("rebound key", "smoketest_rebound", mc -> {
            var mapping = RitualKeyMappings.bindings(4)[1];
            savedBinding = mapping.getKey();
            mapping.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_PAGE_DOWN));
            checks.put("rebound_lane", RitualKeyMappings.laneForKey(GLFW.GLFW_KEY_PAGE_DOWN, 0, 4) == 1);
        });
        act("restore key", 2, mc -> RitualKeyMappings.bindings(4)[1].setKey(savedBinding));
        strikeShot("live chord", "smoketest_live_chord", mc -> {
            pressLane(mc, 0);
            pressLane(mc, 3);
        });
        strikeShot("live perfect", "smoketest_live_perfect", mc -> {
            chartTime = 2000;
            pressLane(mc, 1);
        });
        strikeShot("live good", "smoketest_live_good", mc -> {
            chartTime = 2501 + TableFocus.activeRitual().params.perfectMs();
            pressLane(mc, 2);
        });
        strikeShot("live graze", "smoketest_live_graze", mc -> {
            chartTime = 3001 + TableFocus.activeRitual().params.goodMs();
            pressLane(mc, 3);
        });
        strikeShot("live miss", "smoketest_live_miss", mc -> chartTime = 3501 + TableFocus.activeRitual().params.grazeMs());
        strikeShot("live partial chord", "smoketest_live_mixed", mc -> {
            chartTime = 4000;
            pressLane(mc, 1);
            chartTime += TableFocus.activeRitual().params.grazeMs() + 1;
        });
        act("check live grades", 2, mc -> {
            var r = TableFocus.activeRitual();
            var expected = List.of(Judgement.PERFECT, Judgement.PERFECT, Judgement.GOOD, Judgement.GRAZE, Judgement.MISS, Judgement.GRAZE);
            for (int i = 0; i < expected.size(); i++) checks.put("live_grade_" + i, r.engine.judgementOf(i) == expected.get(i));
        });
    }

    private static void pressLane(Minecraft mc, int lane) {
        key(mc, RitualKeyMappings.bindings(4)[lane].getKey().getValue(), true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void alignment(ScreenEvent.Render.Post event) {
        if (!diagnostics) return;
        var field = TableHudOverlay.activeLayout();
        if (field == null) return;
        var g = event.getGuiGraphics();
        for (int lane = 0; lane < 4; lane++) {
            float[] a = field.anchor(lane);
            int x = Math.round(a[0]);
            g.fill(x, (int)field.top(), x + 1, (int)field.bottom(), 0x88FFFFFF);
            g.drawCenteredString(Minecraft.getInstance().font, Integer.toString(x), x, (int)field.top(), 0xFFFFFFFF);
        }
        g.renderOutline(0, (int)field.bottom(), event.getScreen().width, event.getScreen().height - (int)field.bottom(), 0xFFFFFF00);
        g.drawString(Minecraft.getInstance().font, TableFocus.stage() + " " + chartTime + " ms  y=" + field.strikeY(), 4, 4, 0xFFFFFFFF);
    }

    private static void pumpAutoplay(Screen screen) {
        if (scripted == null || scriptIndex >= script.size()) return;
        long now = scripted.nowMs();
        while (scriptIndex < script.size() && script.get(scriptIndex).timeMs() <= now) {
            InputRecord r = script.get(scriptIndex++);
            int key = RitualKeyMappings.bindings(scripted.pattern.anchors())[r.lane()].getKey().getValue();
            if (r.pressed()) {
                if (!ClientHooks.onScreenKeyPressedPre(screen, key, 0, 0)) screen.keyPressed(key, 0, 0);
            } else if (!ClientHooks.onScreenKeyReleasedPre(screen, key, 0, 0)) {
                screen.keyReleased(key, 0, 0);
            }
        }
    }

    private static void autoplay(ClientRitual ritual, List<InputRecord> inputs) {
        ritual.releaseOnFocusLoss = false;
        scripted = ritual;
        script = inputs;
        scriptIndex = 0;
    }

    private static void key(Minecraft mc, int key, boolean release) {
        Screen screen = mc.screen;
        if (screen == null) return;
        if (!ClientHooks.onScreenKeyPressedPre(screen, key, 0, 0)) screen.keyPressed(key, 0, 0);
        if (release && mc.screen == screen && !ClientHooks.onScreenKeyReleasedPre(screen, key, 0, 0)) screen.keyReleased(key, 0, 0);
    }

    private static void keyUp(Minecraft mc, int key) {
        Screen screen = mc.screen;
        if (screen != null && !ClientHooks.onScreenKeyReleasedPre(screen, key, 0, 0)) screen.keyReleased(key, 0, 0);
    }

    private static void click(Minecraft mc, int offer) {
        if (!(mc.screen instanceof EnchantmentScreen screen)) return;
        double x = screen.getGuiLeft() + 60 + 54, y = screen.getGuiTop() + 14 + 19 * offer + 9;
        boolean cancelled = ClientHooks.onScreenMouseClickedPre(screen, x, y, 0);
        if (!cancelled) screen.mouseClicked(x, y, 0);
        if (screen.getClass() == EnchantmentScreen.class) checks.put("click_" + offer + "_cancelled_vanilla", cancelled);
        else checks.put("click_" + offer + "_screen", screen.getClass().getName());
    }

    private static void hover(Minecraft mc, int offer) {
        if (!(mc.screen instanceof EnchantmentScreen screen)) return;
        double scale = mc.getWindow().getGuiScale();
        double x = (screen.getGuiLeft() + 60 + 30) * scale, y = (screen.getGuiTop() + 14 + 19 * offer + 9) * scale;
        try {
            Field xf = MouseHandler.class.getDeclaredField("xpos");
            Field yf = MouseHandler.class.getDeclaredField("ypos");
            xf.setAccessible(true);
            yf.setAccessible(true);
            xf.setDouble(mc.mouseHandler, x);
            yf.setDouble(mc.mouseHandler, y);
        } catch (ReflectiveOperationException e) {
            log("cannot move the mouse: " + e);
        }
    }

    private static EnchantmentMenu menu(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu instanceof EnchantmentMenu m ? m : null;
    }

    private static void sizeWindow(Minecraft mc, int width, int height) {
        mc.getWindow().setWindowed(width, height);
        if (System.getenv("HYPRLAND_INSTANCE_SIGNATURE") == null) return;
        String target = "window = \"pid:" + ProcessHandle.current().pid() + "\"";
        Thread thread = new Thread(() -> {
            for (String dispatch : new String[]{"hl.dsp.window.float({ action = \"enable\", " + target + " })",
                    "hl.dsp.window.resize({ x = " + width + ", y = " + height + ", " + target + " })", "hl.dsp.window.move({ x = 40, y = 40, " + target + " })"}) {
                try {
                    new ProcessBuilder("hyprctl", "dispatch", dispatch).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                            .start().waitFor();
                } catch (IOException e) {
                    log("hyprctl unavailable: " + e.getMessage());
                    return;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "smoketest-window");
        thread.setDaemon(true);
        thread.start();
    }

    private static void createWorld(Minecraft mc) {
        String name = "SmokeTest" + System.currentTimeMillis();
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(),
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20260925L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                mc.screen);
    }

    private static void stageWorld(Minecraft mc) {
        server(s -> {
            ServerLevel level = s.overworld();
            ServerPlayer player = player(s);
            level.setDayTime(6000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, s);
            BlockPos base = player.blockPosition();
            for (int x = -4; x <= 4; x++) for (int z = -2; z <= 7; z++) {
                level.setBlockAndUpdate(base.offset(x, -1, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                for (int y = 0; y <= 3; y++) level.setBlockAndUpdate(base.offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
            table = base.offset(0, 0, 3);
            var tableBlock = EXPECT.equals("easymagic")
                    ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                            ResourceLocation.fromNamespaceAndPath("easymagic", "enchanting_table")).orElse(Blocks.ENCHANTING_TABLE)
                    : Blocks.ENCHANTING_TABLE;
            level.setBlockAndUpdate(table, tableBlock.defaultBlockState());
            for (BlockPos offset : EnchantingTableBlock.BOOKSHELF_OFFSETS) {
                if (offset.getZ() == -2 && Math.abs(offset.getX()) <= 1) continue;
                level.setBlockAndUpdate(table.offset(offset), Blocks.BOOKSHELF.defaultBlockState());
            }
            player.teleportTo(level, table.getX() + 0.5, table.getY(), table.getZ() - 1.5, 0F, 30F);
            player.setExperienceLevels(60);
        });
    }

    private static void server(java.util.function.Consumer<IntegratedServer> action) {
        IntegratedServer s = Minecraft.getInstance().getSingleplayerServer();
        if (s != null) s.execute(() -> action.accept(s));
    }

    private static ServerPlayer player(IntegratedServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), msg -> log("screenshot " + name));
    }

    private static boolean allPassed() {
        for (Object value : checks.values()) if (value instanceof Boolean b && !b) return false;
        return !checks.containsKey("agent_exception") && !checks.containsKey("timeout");
    }

    private static void finish(Minecraft mc, boolean pass, String reason) {
        finished = true;
        ClientConfig.TABLE_PRESENTATION.set(ClientConfig.TablePresentation.AUTO);
        ClientConfig.REDUCED_MOTION.set(false);
        if (originalGuiScale != null) { mc.options.guiScale().set(originalGuiScale); mc.resizeDisplay(); }
        if (originalVsync != null) mc.options.enableVsync().set(originalVsync);
        if (originalFrameLimit != null) mc.options.framerateLimit().set(originalFrameLimit);
        if (originalPauseOnLostFocus != null) mc.options.pauseOnLostFocus = originalPauseOnLostFocus;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pass", pass);
        result.put("reason", reason);
        result.put("seconds", (Util.getMillis() - START) / 1000);
        result.put("checks", checks);
        try {
            Files.createDirectories(Path.of(OUTPUT));
            Files.writeString(Path.of(OUTPUT, "smoketest-result.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ImmersiveEnchantment.LOGGER.error("SMOKETEST could not write result", e);
        }
        log("finished: pass=" + pass + " (" + reason + ")");
        mc.stop();
    }

    private static void log(String message) {
        ImmersiveEnchantment.LOGGER.info("SMOKETEST {}", message);
    }

    private ClientSmokeTest() {}
}
