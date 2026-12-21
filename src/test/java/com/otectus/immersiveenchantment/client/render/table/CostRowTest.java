package com.otectus.immersiveenchantment.client.render.table;

import com.otectus.immersiveenchantment.client.ResultView;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.ActionKind;
import com.otectus.immersiveenchantment.network.TablePageUpdateS2C.OfferEntry;
import com.otectus.immersiveenchanting.ritual.OutcomeBand;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostRowTest {
    @Test
    void quoteKeepsLevelsAndPointsDistinct() {
        CostRow levels = CostRow.quote(offer(3, 0, 2));
        CostRow points = CostRow.quote(offer(0, 17, 1));
        assertEquals(CostRow.Experience.LEVELS, levels.experience());
        assertEquals(3, levels.experienceAmount());
        assertEquals(2, levels.fuelAmount());
        assertEquals(CostRow.Experience.POINTS, points.experience());
        assertEquals(17, points.experienceAmount());
    }

    @Test
    void freeAndPendingAreDifferentStates() {
        assertTrue(CostRow.quote(offer(0, 0, 0)).free());
        assertEquals(CostRow.State.PENDING, CostRow.quote(null).state());
    }

    @Test
    void spentUsesConfirmedReceiptNotOfferQuote() {
        ResultView receipt = new ResultView(OutcomeBand.STABLE, 91, 94, 3, 2, 1, 0, 5,
                false, false, List.of(), 0, 7, 2, true, 1, 0L);
        CostRow spent = CostRow.spent(receipt);
        assertEquals(CostRow.State.SPENT, spent.state());
        assertEquals(CostRow.Experience.POINTS, spent.experience());
        assertEquals(7, spent.experienceAmount());
        assertEquals(2, spent.fuelAmount());
    }

    @Test
    void negativeTransportValuesAreDefensivelyClamped() {
        CostRow row = new CostRow(CostRow.Experience.LEVELS, -4, -2, CostRow.State.QUOTED);
        assertEquals(0, row.experienceAmount());
        assertEquals(0, row.fuelAmount());
        assertTrue(row.free());
    }

    @Test
    void pairMeasurementNeverSplitsTheIconAndCount() {
        var standard = CostRow.quote(offer(3, 0, 3));
        assertEquals(66, standard.measure(98, 12, 12).width());
        assertEquals(16, standard.measure(98, 12, 12).height());
        var wide = standard.measure(78, 24, 24);
        assertTrue(wide.stacked());
        assertEquals(42, wide.width());
        assertEquals(32, wide.height());
        assertEquals(28, CostRow.quote(offer(1, 0, 0)).measure(80, 12, 12).width());
        assertEquals(30, CostRow.quote(offer(0, 0, 1)).measure(80, 12, 12).width());
        assertEquals(0, CostRow.pending().measure(80, 12, 12).width());
    }

    private static OfferEntry offer(int levels, int points, int fuel) {
        return new OfferEntry(0, ActionKind.BIND_RITUAL, 30, levels, points, fuel,
                null, 0, false, (byte) 2, null, null, false);
    }
}
