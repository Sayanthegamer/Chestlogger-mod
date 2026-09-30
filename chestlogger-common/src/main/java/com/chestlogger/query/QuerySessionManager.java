package com.chestlogger.query;

import com.chestlogger.event.ActionType;
import com.chestlogger.event.SlotDelta;
import com.chestlogger.event.TransactionLogEntry;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages active query sessions, mapping transaction logs into bounded, paginated payload frames.
 */
public final class QuerySessionManager {
    public static final int DEFAULT_PAGE_SIZE = 25;
    private static final long SESSION_TTL_MS = 5 * 60 * 1000L; // 5 minutes
    private static final UUID NIL_UUID = new UUID(0L, 0L);

    private final int pageSize;
    private final Map<UUID, SessionEntry> sessions = new ConcurrentHashMap<>();

    public QuerySessionManager() {
        this(DEFAULT_PAGE_SIZE);
    }

    public QuerySessionManager(int pageSize) {
        this.pageSize = Math.max(1, pageSize);
    }

    public synchronized PagedResult<DisplayRecord> createSession(
            UUID queryId,
            String containerType,
            String dimension,
            long packedBlockPos,
            List<TransactionLogEntry> records,
            int initialPage
    ) {
        return createSession(queryId, containerType, dimension, packedBlockPos, records, initialPage, this.pageSize);
    }

    public synchronized PagedResult<DisplayRecord> createSession(
            UUID queryId,
            String containerType,
            String dimension,
            long packedBlockPos,
            List<TransactionLogEntry> records,
            int initialPage,
            int customPageSize
    ) {
        cleanupExpired();

        List<DisplayRecord> displayRecords = new ArrayList<>();
        if (records != null) {
            for (TransactionLogEntry entry : records) {
                UUID actorUuid = entry.actorUuid() != null ? entry.actorUuid() : NIL_UUID;
                String actorName = entry.actorName() != null ? entry.actorName() : "System";
                String entryDim = entry.dimension() != null ? entry.dimension() : dimension;
                long entryPos = entry.packedBlockPos() != 0L ? entry.packedBlockPos() : packedBlockPos;

                if (entry.deltas().isEmpty()) {
                    String resolvedItem;
                    int deltaQty;
                    int slotIndex;
                    if (entry.actionType() == ActionType.CONTAINER_PLACE) {
                        resolvedItem = resolveContainerItemId(containerType);
                        deltaQty = 1;
                        slotIndex = -1;
                    } else if (entry.actionType() == ActionType.CONTAINER_BREAK) {
                        resolvedItem = resolveContainerItemId(containerType);
                        deltaQty = -1;
                        slotIndex = -1;
                    } else {
                        resolvedItem = "minecraft:air";
                        deltaQty = 0;
                        slotIndex = 0;
                    }
                    displayRecords.add(new DisplayRecord(
                            entry.sequenceId(),
                            entry.timestampMs(),
                            actorUuid,
                            actorName,
                            entry.actorType().getWireId(),
                            entry.actionType().getWireId(),
                            slotIndex,
                            resolvedItem,
                            deltaQty,
                            0L,
                            entryDim,
                            entryPos
                    ));
                } else {
                    for (SlotDelta delta : entry.deltas()) {
                        displayRecords.add(new DisplayRecord(
                                entry.sequenceId(),
                                entry.timestampMs(),
                                actorUuid,
                                actorName,
                                entry.actorType().getWireId(),
                                entry.actionType().getWireId(),
                                delta.slotIndex(),
                                delta.itemId(),
                                delta.deltaQuantity(),
                                delta.metadataFingerprint(),
                                entryDim,
                                entryPos
                        ));
                    }
                }
            }
        }

        int effPageSize = customPageSize > 0 ? customPageSize : this.pageSize;
        SessionEntry session = new SessionEntry(
                queryId != null ? queryId : UUID.randomUUID(),
                containerType != null ? containerType : "Container",
                dimension != null ? dimension : "minecraft:overworld",
                packedBlockPos,
                displayRecords,
                System.currentTimeMillis(),
                effPageSize
        );
        sessions.put(session.queryId, session);

        return slicePage(session, initialPage);
    }

    public synchronized PagedResult<DisplayRecord> getPage(UUID queryId, int pageIndex) {
        return getPage(queryId, pageIndex, 0);
    }

    public synchronized PagedResult<DisplayRecord> getPage(UUID queryId, int pageIndex, int customPageSize) {
        if (queryId == null) {
            return null;
        }
        SessionEntry session = sessions.get(queryId);
        if (session == null) {
            return null;
        }
        session.lastAccessTimeMs = System.currentTimeMillis();
        if (customPageSize > 0) {
            session.pageSize = customPageSize;
        }
        return slicePage(session, pageIndex);
    }

    public synchronized boolean hasSession(UUID queryId) {
        return queryId != null && sessions.containsKey(queryId);
    }

    public synchronized void invalidate(UUID queryId) {
        if (queryId != null) {
            sessions.remove(queryId);
        }
    }

    private PagedResult<DisplayRecord> slicePage(SessionEntry session, int requestedPage) {
        int effPageSize = session.pageSize > 0 ? session.pageSize : this.pageSize;
        int total = session.records.size();
        int pages = Math.max(1, (int) Math.ceil((double) total / effPageSize));
        int clampedPage = Math.max(1, Math.min(requestedPage, pages));
        return PagedResult.of(session.records, clampedPage, effPageSize);
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        sessions.entrySet().removeIf(e -> (now - e.getValue().lastAccessTimeMs) > SESSION_TTL_MS);
    }

    private static final class SessionEntry {
        final UUID queryId;
        final String containerType;
        final String dimension;
        final long packedBlockPos;
        final List<DisplayRecord> records;
        long lastAccessTimeMs;
        int pageSize;

        SessionEntry(UUID queryId, String containerType, String dimension, long packedBlockPos, List<DisplayRecord> records, long lastAccessTimeMs, int pageSize) {
            this.queryId = queryId;
            this.containerType = containerType;
            this.dimension = dimension;
            this.packedBlockPos = packedBlockPos;
            this.records = records;
            this.lastAccessTimeMs = lastAccessTimeMs;
            this.pageSize = pageSize;
        }
    }

    public static String resolveContainerItemId(String containerType) {
        if (containerType == null || containerType.isBlank()) {
            return "minecraft:chest";
        }
        String clean = containerType.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("minecraft:")) {
            return clean;
        }
        if (clean.contains("double chest") || clean.equals("chest")) {
            return "minecraft:chest";
        }
        if (clean.contains("trapped")) {
            return "minecraft:trapped_chest";
        }
        return "minecraft:" + clean.replace(" ", "_");
    }
}
