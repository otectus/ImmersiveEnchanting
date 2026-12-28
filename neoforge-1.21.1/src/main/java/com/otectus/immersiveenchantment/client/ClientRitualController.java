package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import com.otectus.immersiveenchanting.api.AbortReason;
import com.otectus.immersiveenchantment.config.ClientConfig;
import com.otectus.immersiveenchantment.network.ModNetwork;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.network.RitualCancelC2S;
import com.otectus.immersiveenchantment.network.RitualInputBatchC2S;
import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchantment.network.RitualStartedS2C;
import com.otectus.immersiveenchantment.network.StartRitualC2S;
import com.otectus.immersiveenchantment.registry.ModSounds;
import com.otectus.immersiveenchantment.ritual.InputRecord;
import com.otectus.immersiveenchantment.ritual.PatternGenerator;
import com.otectus.immersiveenchantment.ritual.RitualParams;
import com.otectus.immersiveenchantment.ritual.RitualPattern;
import com.otectus.immersiveenchantment.ritual.ScoreResult;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import com.otectus.immersiveenchantment.enchanting.EnchantmentSupport;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The client side of a real (server-backed) ritual: IDLE -> REQUESTED -> PLAYING -> AWAITING_RESULT -> RESULT.
 * Single authority for timed ritual transitions across both world-space table focus and compatible screen mode.
 */
public final class ClientRitualController {
    public enum Phase { IDLE, REQUESTED, PLAYING, AWAITING_RESULT, RESULT }

    private static final long REQUEST_TIMEOUT_MS = 6_000;
    private static final long RESULT_TIMEOUT_MS = 12_000;
    public static final long RESULT_MIN_MS = 600;
    private static final long RESULT_AUTO_CLOSE_MS = 12_000;
    private static final int MAX_CANCELLED_REQUESTS = 16;

    private static Phase phase = Phase.IDLE;
    private static ClientRitual ritual;
    private static UUID sessionId;
    private static int containerId = -1;
    private static int nextRequestId = 1;
    private static int activeRequestId;
    private static long phaseSince;
    private static boolean cancelOnArrival;
    private static ResultView result;
    /** Preserved receipt for the grimoire after RESULT auto-timeout until user acts or starts a new operation. */
    private static ResultView preservedReceipt;
    private static ScoreResult localResult;
    /** Sessions whose screen closed mid-ritual; their outcomes are reported in chat. */
    private static final ArrayDeque<UUID> ORPHANS = new ArrayDeque<>();
    /** Requests cancelled in flight, remembered across reopen so late starts are cancelled once. */
    private static final ArrayDeque<Integer> CANCELLED_REQUESTS = new ArrayDeque<>();
    private static Component message;
    private static long messageUntil;
    private static long lastAdvancedFrame = -1;
    /**
     * Keys seen going down and not yet up while the ritual owns input. A key still held from the ritual (or its
     * auto-repeat, which arrives as another press) neither dismisses the result nor confirms an abandon.
     */
    private static final Set<Integer> heldKeys = new HashSet<>();
    private static final Set<Integer> heldMouse = new HashSet<>();

    /** Optional hook invoked whenever the authoritative result arrives (for world-table binding finish). */
    @Nullable
    private static java.util.function.Consumer<ResultView> resultListener;
    @Nullable
    private static Runnable resetListener;

    public static void setListeners(@Nullable java.util.function.Consumer<ResultView> onResult, @Nullable Runnable onReset) {
        resultListener = onResult;
        resetListener = onReset;
    }

    public static Phase phase() {
        return phase;
    }

    public static boolean isActive() {
        return phase != Phase.IDLE;
    }

    public static boolean isPlaying() {
        return phase == Phase.PLAYING;
    }

    @Nullable
    public static ClientRitual ritual() {
        return ritual;
    }

    @Nullable
    public static ResultView result() {
        return result;
    }

    /** Latest receipt for the world grimoire, surviving automatic result-phase timeout until cleared by user action. */
    @Nullable
    public static ResultView receipt() {
        return result != null ? result : preservedReceipt;
    }

    public static void clearReceipt() {
        preservedReceipt = null;
    }

    @Nullable
    public static UUID sessionId() {
        return sessionId;
    }

    @Nullable
    public static ScoreResult localResult() {
        return localResult;
    }

    public static int containerId() {
        return containerId;
    }

    // ---- lifecycle ------------------------------------------------------------------------------------------------

    public static void requestStart(int menuContainerId, int offerIndex) {
        requestStart(menuContainerId, offerIndex, null, -1);
    }

    public static void requestStart(int menuContainerId, int offerIndex, @Nullable UUID openToken, int revision) {
        if (phase != Phase.IDLE) return;
        phase = Phase.REQUESTED;
        phaseSince = System.currentTimeMillis();
        containerId = menuContainerId;
        activeRequestId = nextRequestId++;
        cancelOnArrival = false;
        preservedReceipt = null;
        ModNetwork.sendToServer(new StartRitualC2S(menuContainerId, offerIndex,
                (float) ClientConfig.get(ClientConfig.TIMING_ASSIST), activeRequestId, openToken, revision));
    }

    static void onStarted(RitualStartedS2C msg) {
        if (msg.sessionId().equals(sessionId)) return;
        if (msg.requestId() != 0 && CANCELLED_REQUESTS.remove(msg.requestId())) {
            ModNetwork.sendToServer(new RitualCancelC2S(msg.sessionId()));
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean reqMatches = msg.requestId() == 0 || msg.requestId() == activeRequestId;
        boolean expected = phase == Phase.REQUESTED && !cancelOnArrival && reqMatches && msg.containerId() == containerId
                && mc.player != null && mc.player.containerMenu.containerId == msg.containerId();
        if (msg.generatorVersion() != PatternGenerator.VERSION) {
            ModNetwork.sendToServer(new RitualCancelC2S(msg.sessionId()));
            showMessage(Component.translatable(AbortReason.VERSION_MISMATCH.translationKey()));
            reset();
            return;
        }
        if (!expected) {
            ModNetwork.sendToServer(new RitualCancelC2S(msg.sessionId()));
            if (phase == Phase.REQUESTED && reqMatches) reset();
            return;
        }
        RitualParams params = msg.params().sanitized();
        RitualPattern pattern = PatternGenerator.generate(params, msg.patternSeed());
        Component clue = null;
        if (msg.clueId() != null && mc.level != null) {
            var reg = mc.level.registryAccess().registry(Registries.ENCHANTMENT);
            if (reg.isPresent() && reg.get().getHolder(msg.clueId()).isPresent()) {
                clue = EnchantmentSupport.fullName(mc.level.registryAccess(), msg.clueId(), msg.clueLevel());
            }
        }
        sessionId = msg.sessionId();
        ritual = new ClientRitual(params, pattern, msg.theme(), clue, msg.containerId(), new NetworkHost(msg.sessionId()));
        phase = Phase.PLAYING;
        phaseSince = System.currentTimeMillis();
        RitualSounds.play(ModSounds.RITUAL_BEGIN.get(), 1.0F);
    }

    static void onResolved(RitualResolvedS2C msg) {
        if (ORPHANS.remove(msg.sessionId())) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) mc.gui.getChat().addMessage(orphanSummary(ResultView.of(msg)));
            return;
        }
        if (phase == Phase.RESULT || sessionId == null || !sessionId.equals(msg.sessionId())) return;
        if (localResult != null && Math.abs(localResult.finalScore() - msg.score()) > 1e-6 && !msg.abandoned()) {
            ImmersiveEnchantment.LOGGER.warn("Ritual {}: local score {} differs from the server's {}", msg.sessionId(), localResult.finalScore(), msg.score());
        }
        result = ResultView.of(msg);
        preservedReceipt = result;
        phase = Phase.RESULT;
        phaseSince = System.currentTimeMillis();
        // If nothing actually bound (e.g. incomplete Apotheosis infusion), do not play a victorious binding sound.
        if (result.boundAnything()) {
            RitualSounds.result(msg.band());
        } else {
            RitualSounds.play(ModSounds.RITUAL_FAILURE.get(), 1.0F);
        }
        if (resultListener != null) resultListener.accept(result);
    }

    static void onAborted(RitualAbortedS2C msg) {
        if (msg.sessionId() != null && ORPHANS.remove(msg.sessionId())) {
            return;
        }
        if (msg.sessionId() == null && msg.requestId() != 0 && CANCELLED_REQUESTS.remove(msg.requestId())) {
            return;
        }
        if (phase == Phase.IDLE || phase == Phase.RESULT) return;
        if (msg.sessionId() != null && !msg.sessionId().equals(sessionId)) return;
        if (msg.sessionId() == null) {
            if (phase != Phase.REQUESTED) return;
            if (msg.requestId() != 0 && msg.requestId() != activeRequestId) return;
        }
        boolean quiet = msg.reason() == AbortReason.BYPASSED
                || (msg.reason() == AbortReason.CANCELLED && phase == Phase.AWAITING_RESULT);
        if (!quiet) showMessage(msg.detail() != null ? msg.detail() : Component.translatable(msg.reason().translationKey()));
        reset();
    }

    /** Advances once per rendered client frame, guarded by {@code frameId} to prevent double advancement. */
    public static void frame(long frameId) {
        if (frameId == lastAdvancedFrame) return;
        lastAdvancedFrame = frameId;
        frame();
    }

    /** Per frame advancement. Prefer {@link #frame(long)} from render hooks. */
    public static void frame() {
        long now = System.currentTimeMillis();
        switch (phase) {
            case REQUESTED -> {
                if (now - phaseSince > REQUEST_TIMEOUT_MS) {
                    rememberCancelledRequest(activeRequestId);
                    showMessage(Component.translatable("immersive_enchanting.abort.timeout"));
                    reset();
                }
            }
            case PLAYING -> {
                if (ritual != null) ritual.update();
            }
            case AWAITING_RESULT -> {
                if (ritual != null) ritual.update();
                if (now - phaseSince > RESULT_TIMEOUT_MS) {
                    if (sessionId != null) rememberOrphan(sessionId);
                    showMessage(Component.translatable("immersive_enchanting.abort.timeout"));
                    reset();
                }
            }
            case RESULT -> {
                if (now - phaseSince > RESULT_AUTO_CLOSE_MS) {
                    // Preserve receipt for world grimoire inspection while returning controller to IDLE.
                    ResultView kept = result;
                    reset();
                    preservedReceipt = kept;
                }
            }
            default -> {
            }
        }
    }

    /** The screen closed: an unfinished ritual is abandoned (the server decides whether that is free). */
    public static void onScreenClosed() {
        if (phase == Phase.PLAYING && ritual != null) {
            if (sessionId != null) rememberOrphan(sessionId);
            ritual.abandon();
        } else if (phase == Phase.AWAITING_RESULT) {
            if (sessionId != null) rememberOrphan(sessionId);
        } else if (phase == Phase.REQUESTED) {
            cancelOnArrival = true;
            rememberCancelledRequest(activeRequestId);
            reset();
            return;
        }
        preservedReceipt = null;
        reset();
    }

    private static void rememberOrphan(UUID id) {
        if (ORPHANS.contains(id)) return;
        ORPHANS.addLast(id);
        while (ORPHANS.size() > 8) ORPHANS.removeFirst();
    }

    private static void rememberCancelledRequest(int reqId) {
        if (reqId == 0 || CANCELLED_REQUESTS.contains(reqId)) return;
        CANCELLED_REQUESTS.addLast(reqId);
        while (CANCELLED_REQUESTS.size() > MAX_CANCELLED_REQUESTS) CANCELLED_REQUESTS.removeFirst();
    }

    /**
     * The outcome of a ritual whose table closed first, for chat: the band, what happened to each enchantment and what
     * it cost - the same facts as the result panel, which is no longer there to show them.
     */
    static Component orphanSummary(ResultView view) {
        Component band = Component.translatable(view.abandoned() ? "immersive_enchanting.result.abandoned"
                : "immersive_enchanting.result." + view.band().id()).withStyle(view.band().isFailure() ? ChatFormatting.RED : ChatFormatting.GOLD);
        List<Component> fates = new ArrayList<>();
        for (ResultView.Line line : view.lines()) {
            fates.add(switch (line.fate()) {
                case KEPT -> Component.translatable("immersive_enchanting.result.kept", line.name()).withStyle(ChatFormatting.GREEN);
                case WEAKENED -> Component.translatable("immersive_enchanting.result.weakened", line.name(),
                        Component.translatable("enchantment.level." + line.toLevel())).withStyle(ChatFormatting.YELLOW);
                case LOST -> Component.translatable("immersive_enchanting.result.lost", line.name()).withStyle(ChatFormatting.RED);
            });
        }
        Component cost = view.xpLevels() == 0 && view.xpPoints() == 0 && view.lapis() == 0
                ? Component.translatable("immersive_enchanting.result.no_cost")
                : view.xpPoints() > 0 ? Component.translatable("immersive_enchanting.result.cost_points", view.xpPoints(), view.lapis())
                : Component.translatable("immersive_enchanting.result.cost", view.xpLevels(), view.lapis());
        return Component.translatable("immersive_enchanting.result.orphan", band,
                fates.isEmpty() ? Component.literal("-") : ComponentUtils.formatList(fates, Component.literal(", ")),
                cost.copy().withStyle(ChatFormatting.GRAY));
    }

    public static void reset() {
        heldKeys.clear();
        heldMouse.clear();
        phase = Phase.IDLE;
        ritual = null;
        sessionId = null;
        result = null;
        localResult = null;
        containerId = -1;
        phaseSince = System.currentTimeMillis();
        if (resetListener != null) resetListener.run();
    }

    public static void onLogout() {
        reset();
        preservedReceipt = null;
        heldKeys.clear();
        heldMouse.clear();
        ORPHANS.clear();
        CANCELLED_REQUESTS.clear();
        cancelOnArrival = false;
        message = null;
    }

    // ---- input ----------------------------------------------------------------------------------------------------

    public static void keyPressed(int keyCode, int scanCode) {
        boolean fresh = heldKeys.add(keyCode);
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (fresh) escape();
            return;
        }
        switch (phase) {
            case PLAYING -> {
                if (ritual != null) ritual.press(RitualKeyMappings.laneForKey(keyCode, scanCode, ritual.pattern.anchors()));
            }
            case RESULT -> {
                if (fresh) dismissResult();
            }
            default -> {
            }
        }
    }

    public static void keyReleased(int keyCode, int scanCode) {
        heldKeys.remove(keyCode);
        if (phase == Phase.PLAYING && ritual != null) {
            ritual.release(RitualKeyMappings.laneForKey(keyCode, scanCode, ritual.pattern.anchors()));
        }
    }

    public static void mousePressed(int button) {
        boolean fresh = heldMouse.add(button);
        switch (phase) {
            case PLAYING -> {
                if (ritual != null) ritual.press(RitualKeyMappings.laneForMouse(button, ritual.pattern.anchors()));
            }
            case RESULT -> {
                if (fresh) dismissResult();
            }
            default -> {
            }
        }
    }

    public static void mouseReleased(int button) {
        heldMouse.remove(button);
        if (phase == Phase.PLAYING && ritual != null) {
            ritual.release(RitualKeyMappings.laneForMouse(button, ritual.pattern.anchors()));
        }
    }

    /** Explicit dismissal of RESULT after the 600 ms guard (used by TableFocus after take or receipt close). */
    public static boolean tryDismissResult() {
        if (phase == Phase.RESULT && result != null && result.ageMs() >= RESULT_MIN_MS) {
            reset();
            return true;
        }
        return false;
    }

    /** Clears held-key tracking (e.g. on focus loss) and releases any held lanes once. */
    public static void releaseAllHeld() {
        heldKeys.clear();
        heldMouse.clear();
        if (phase == Phase.PLAYING && ritual != null) {
            for (int lane = 0; lane < ritual.pattern.anchors(); lane++) {
                if (ritual.isDown(lane)) ritual.release(lane);
            }
        }
    }

    private static void escape() {
        switch (phase) {
            case REQUESTED -> {
                cancelOnArrival = true;
                rememberCancelledRequest(activeRequestId);
                reset();
            }
            case PLAYING -> {
                if (ritual == null) return;
                long now = ritual.nowMs();
                if (ritual.inCountIn() || ritual.escArmedUntilMs > now) {
                    ritual.abandon();
                } else {
                    ritual.escArmedUntilMs = now + 3000;
                }
            }
            case RESULT -> dismissResult();
            default -> {
            }
        }
    }

    private static void dismissResult() {
        if (result != null && result.ageMs() >= RESULT_MIN_MS) reset();
    }

    // ---- messages -------------------------------------------------------------------------------------------------

    /** A notice over the table, kept long enough to read: at least five seconds, longer for longer text. */
    public static void showMessage(Component text) {
        message = text;
        messageUntil = System.currentTimeMillis() + Math.max(5000, 1500 + 60L * text.getString().length());
    }

    @Nullable
    public static Component message() {
        return message != null && System.currentTimeMillis() < messageUntil ? message : null;
    }

    public static float messageAlpha() {
        long left = messageUntil - System.currentTimeMillis();
        return Math.max(0f, Math.min(1f, left / 500f));
    }

    /** Sends inputs to the server; the server's answer ends the ritual. */
    private record NetworkHost(UUID session) implements ClientRitual.Host {
        @Override
        public void sendInputs(int sequence, List<InputRecord> inputs, boolean complete) {
            int max = RitualInputBatchC2S.MAX_INPUTS_PER_PACKET;
            int start = 0;
            do {
                int end = Math.min(inputs.size(), start + max);
                boolean last = end >= inputs.size();
                ModNetwork.sendToServer(new RitualInputBatchC2S(session, SequenceCounter.next(session), complete && last,
                        List.copyOf(inputs.subList(start, end))));
                start = end;
            } while (start < inputs.size());
        }

        @Override
        public void cancel() {
            ModNetwork.sendToServer(new RitualCancelC2S(session));
            if (session.equals(sessionId)) {
                phase = Phase.AWAITING_RESULT;
                phaseSince = System.currentTimeMillis();
            }
        }

        @Override
        public void finished(ClientRitual finishedRitual, ScoreResult local) {
            if (!session.equals(sessionId)) return;
            localResult = local;
            phase = Phase.AWAITING_RESULT;
            phaseSince = System.currentTimeMillis();
        }
    }

    /** Wire sequence numbers per session (a ritual's own chunk counter may split into several packets). */
    private static final class SequenceCounter {
        private static UUID current;
        private static int next;

        static int next(UUID session) {
            if (!session.equals(current)) {
                current = session;
                next = 0;
            }
            return next++;
        }
    }

    private ClientRitualController() {}
}
