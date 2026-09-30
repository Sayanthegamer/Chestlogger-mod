package com.chestlogger.container;

import com.chestlogger.event.*;
import com.chestlogger.index.IndexPointer;
import com.chestlogger.index.IndexQueryFilter;
import com.chestlogger.index.PersistentIndexManager;
import com.chestlogger.query.DisplayRecord;
import com.chestlogger.query.PagedResult;
import com.chestlogger.query.QuerySessionManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Fabric Double Chest Transaction Partitioning & Merge Tests")
class FabricDoubleChestTransactionTest {

    @Test
    @DisplayName("Should partition slot deltas across left (<27) and right (>=27) halves with zero duplication")
    void testDoubleChestTransactionPartitionsSlotsAcrossHalvesWithoutDuplication() {
        TransactionEventQueue queue = new TransactionEventQueue(100);
        ContainerTracker tracker = new ContainerTracker(queue, 1L);

        long leftPos = BlockPosUtil.pack(10, 64, 20);
        long rightPos = BlockPosUtil.pack(11, 64, 20);
        String dim = "minecraft:overworld";
        UUID playerUuid = UUID.randomUUID();

        ContainerContext context = FabricContainerContextResolver.createDoubleChestContext(dim, leftPos, rightPos, "Large Chest");

        ContainerSnapshot pre = new ContainerSnapshot(54);
        ContainerSnapshot post = new ContainerSnapshot(54);

        // Put 1 diamond in slot 5 (left half) and 1 gold in slot 40 (right half)
        post.setSlot(5, "minecraft:diamond", 1, 0L);
        post.setSlot(40, "minecraft:gold_ingot", 1, 0L);

        boolean processed = tracker.processTransaction(
                pre, post, ActionType.PICKUP, ActorType.PLAYER, playerUuid, "Steve", context
        );

        assertThat(processed).isTrue();
        assertThat(queue.getDepth()).isEqualTo(2);

        List<TransactionLogEntry> entries = new ArrayList<>();
        queue.drain(entries, 2);

        // First entry belongs to left half (slot 5)
        TransactionLogEntry leftEntry = entries.stream()
                .filter(e -> e.packedBlockPos() == leftPos)
                .findFirst().orElseThrow();
        assertThat(leftEntry.deltas()).hasSize(1);
        assertThat(leftEntry.deltas().get(0).slotIndex()).isEqualTo(5);
        assertThat(leftEntry.deltas().get(0).itemId()).isEqualTo("minecraft:diamond");

        // Second entry belongs to right half (slot 40)
        TransactionLogEntry rightEntry = entries.stream()
                .filter(e -> e.packedBlockPos() == rightPos)
                .findFirst().orElseThrow();
        assertThat(rightEntry.deltas()).hasSize(1);
        assertThat(rightEntry.deltas().get(0).slotIndex()).isEqualTo(40);
        assertThat(rightEntry.deltas().get(0).itemId()).isEqualTo("minecraft:gold_ingot");

        // Both share same transaction ID but separate sequence IDs
        assertThat(leftEntry.transactionId()).isEqualTo(rightEntry.transactionId());
        assertThat(leftEntry.sequenceId()).isNotEqualTo(rightEntry.sequenceId());
    }

    @Test
    @DisplayName("Should only create record for the specific half when deltas only occur in that half")
    void testDoubleChestTransactionSingleHalfOnlyAttributedToThatHalf() {
        TransactionEventQueue queue = new TransactionEventQueue(100);
        ContainerTracker tracker = new ContainerTracker(queue, 1L);

        long leftPos = BlockPosUtil.pack(10, 64, 20);
        long rightPos = BlockPosUtil.pack(11, 64, 20);
        String dim = "minecraft:overworld";
        UUID playerUuid = UUID.randomUUID();

        ContainerContext context = FabricContainerContextResolver.createDoubleChestContext(dim, leftPos, rightPos, "Large Chest");

        ContainerSnapshot pre = new ContainerSnapshot(54);
        ContainerSnapshot post = new ContainerSnapshot(54);

        // Put 1 diamond in slot 5 ONLY (left half)
        post.setSlot(5, "minecraft:diamond", 1, 0L);

        boolean processed = tracker.processTransaction(
                pre, post, ActionType.PICKUP, ActorType.PLAYER, playerUuid, "Steve", context
        );

        assertThat(processed).isTrue();
        // Crucial: exactly 1 record, NOT duplicated to right half
        assertThat(queue.getDepth()).isEqualTo(1);

        List<TransactionLogEntry> entries = new ArrayList<>();
        queue.drain(entries, 1);
        assertThat(entries.get(0).packedBlockPos()).isEqualTo(leftPos);
        assertThat(entries.get(0).deltas().get(0).itemId()).isEqualTo("minecraft:diamond");
    }

    @Test
    @DisplayName("Query with exactBlockPositions merges historic single chest logs from both halves without duplicates")
    void testDoubleChestInspectionMergesOldAndNewLogsFromBothHalves(@TempDir File tempDir) throws IOException {
        PersistentIndexManager indexManager = new PersistentIndexManager(tempDir);

        long leftPos = BlockPosUtil.pack(10, 64, 20);
        long rightPos = BlockPosUtil.pack(11, 64, 20);
        String dim = "minecraft:overworld";
        UUID playerUuid = UUID.randomUUID();

        // 1. Historic log when leftPos was a single chest
        IndexPointer oldLeft = new IndexPointer(1L, 1000L, playerUuid, "minecraft:dirt", dim, leftPos, 0, 32L, 0);
        // 2. Historic log when rightPos was a single chest
        IndexPointer oldRight = new IndexPointer(2L, 2000L, playerUuid, "minecraft:cobblestone", dim, rightPos, 0, 32L, 0);
        // 3. New log after becoming double chest at left half
        IndexPointer newDoubleLeft = new IndexPointer(3L, 3000L, playerUuid, "minecraft:diamond", dim, leftPos, 0, 32L, 0);

        indexManager.index(oldLeft);
        indexManager.index(oldRight);
        indexManager.index(newDoubleLeft);

        // Inspecting either half with partner positions included
        IndexQueryFilter mergedFilter = IndexQueryFilter.builder()
                .dimension(dim)
                .exactBlockPositions(Set.of(leftPos, rightPos))
                .build();

        List<IndexPointer> results = indexManager.query(mergedFilter);
        assertThat(results).hasSize(3);
        assertThat(results.stream().map(IndexPointer::itemId).toList())
                .containsExactlyInAnyOrder("minecraft:dirt", "minecraft:cobblestone", "minecraft:diamond");

        // Inspecting leftPos alone when converted back to a single chest (partner removed)
        IndexQueryFilter singleFilter = IndexQueryFilter.builder()
                .dimension(dim)
                .exactBlockPos(leftPos)
                .build();

        List<IndexPointer> singleResults = indexManager.query(singleFilter);
        assertThat(singleResults).hasSize(2);
        assertThat(singleResults.stream().map(IndexPointer::itemId).toList())
                .containsExactlyInAnyOrder("minecraft:dirt", "minecraft:diamond");
    }
}
