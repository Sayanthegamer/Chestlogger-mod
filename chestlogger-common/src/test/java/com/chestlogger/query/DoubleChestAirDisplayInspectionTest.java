package com.chestlogger.query;

import com.chestlogger.event.ActionType;
import com.chestlogger.event.ActorType;
import com.chestlogger.event.BlockPosUtil;
import com.chestlogger.event.SlotDelta;
import com.chestlogger.event.TransactionLogEntry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Double Chest Air Display & Inspection Parity Tests")
class DoubleChestAirDisplayInspectionTest {

    @Test
    @DisplayName("QuerySessionManager creates valid DisplayRecords for all 54 double chest slots without air artifacts")
    void testDoubleChest54SlotDisplayRecords() {
        QuerySessionManager manager = new QuerySessionManager(50);
        UUID queryId = UUID.randomUUID();
        UUID playerUuid = UUID.randomUUID();
        String dimension = "minecraft:overworld";
        long leftPos = BlockPosUtil.pack(100, 64, -200);

        List<TransactionLogEntry> entries = new ArrayList<>();

        // Add 54 transactions across slots 0 to 53
        for (int slot = 0; slot < 54; slot++) {
            String itemId = (slot < 27) ? "minecraft:diamond" : "minecraft:gold_ingot";
            entries.add(new TransactionLogEntry(
                    (long) (slot + 1),
                    System.currentTimeMillis() + slot * 100L,
                    UUID.randomUUID(),
                    ActionType.PLACE,
                    ActorType.PLAYER,
                    playerUuid,
                    "Steve",
                    dimension,
                    leftPos,
                    List.of(new SlotDelta(slot, itemId, 1, 0, 1, 0L))
            ));
        }

        PagedResult<DisplayRecord> page = manager.createSession(
                queryId, "Double Chest", dimension, leftPos, entries, 1
        );

        assertThat(page).isNotNull();
        assertThat(page.totalElements()).isEqualTo(54);
        assertThat(page.items()).hasSize(50); // Page size is 50

        // Assert NO DisplayRecord in the item transactions has "minecraft:air" or quantity 0
        assertThat(page.items()).allSatisfy(record -> {
            assertThat(record.itemId()).isNotEqualTo("minecraft:air");
            assertThat(record.quantityDelta()).isEqualTo(1);
            assertThat(record.actorName()).isEqualTo("Steve");
        });

        // Verify slot 0 (left half) and slot 27+ (right half) are accurately recorded
        assertThat(page.items().get(0).slotIndex()).isEqualTo(0);
        assertThat(page.items().get(0).itemId()).isEqualTo("minecraft:diamond");
        assertThat(page.items().get(27).slotIndex()).isEqualTo(27);
        assertThat(page.items().get(27).itemId()).isEqualTo("minecraft:gold_ingot");
    }
}
