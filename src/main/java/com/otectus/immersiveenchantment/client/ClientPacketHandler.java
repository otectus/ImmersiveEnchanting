package com.otectus.immersiveenchantment.client;

import com.otectus.immersiveenchantment.client.table.ObservedTables;
import com.otectus.immersiveenchantment.client.table.TableFocus;
import com.otectus.immersiveenchantment.network.OfferDifficultyS2C;
import com.otectus.immersiveenchantment.network.RitualAbortedS2C;
import com.otectus.immersiveenchantment.network.RitualResolvedS2C;
import com.otectus.immersiveenchantment.network.RitualStartedS2C;
import com.otectus.immersiveenchantment.network.TableContextS2C;
import com.otectus.immersiveenchantment.network.TableDisplayFinishS2C;
import com.otectus.immersiveenchantment.network.TableDisplaySyncS2C;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C;
import com.otectus.immersiveenchantment.network.TableTransferResultS2C;

/** Client-side packet entry points, reached only through {@code DistExecutor}. Main thread. */
public final class ClientPacketHandler {
    public static void onStarted(RitualStartedS2C msg) {
        ClientRitualController.onStarted(msg);
    }

    public static void onResolved(RitualResolvedS2C msg) {
        ClientRitualController.onResolved(msg);
    }

    public static void onAborted(RitualAbortedS2C msg) {
        ClientRitualController.onAborted(msg);
    }

    public static void onOfferDifficulty(OfferDifficultyS2C msg) {
        OfferPreview.set(msg);
    }

    public static void onTableContext(TableContextS2C msg) {
        TableFocus.onTableContext(msg);
    }

    public static void onTablePageUpdate(TablePageUpdateS2C msg) {
        TableFocus.onTablePageUpdate(msg);
    }

    public static void onTableTransferResult(TableTransferResultS2C msg) {
        TableFocus.onTableTransferResult(msg);
    }

    public static void onTableDisplaySync(TableDisplaySyncS2C msg) {
        ObservedTables.onSync(msg);
    }

    public static void onTableDisplayFinish(TableDisplayFinishS2C msg) {
        ObservedTables.onFinish(msg);
    }

    private ClientPacketHandler() {}
}
