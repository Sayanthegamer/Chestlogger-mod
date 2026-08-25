# Implementation Plan: Fix Double Chest Transaction Logging & Air Display Bug

## Phase 1: Fabric 26.2 Container Context Resolution & 54-Slot Mixin Tracking (`chestlogger-fabric`) [checkpoint: 2d00833]
- [x] Task: (TDD Red) Create test fixtures and unit tests for Fabric double chest container context resolution 2933343
  - [x] Write tests simulating double chest `MenuProvider` and `CompoundContainer` menu opening
  - [x] Write tests verifying `ContainerContext` is populated with primary and secondary packed positions for double chests
  - [x] Verify tests fail before implementation
- [x] Task: (TDD Green) Fix `ServerPlayerMixin` and `AbstractContainerMenuMixin` for double chest support 2d00833
  - [x] Update `ServerPlayerMixin.openMenu` to inspect `player.containerMenu.slots` and resolve `CompoundContainer` (via `CompoundContainerAccessor`)
  - [x] Ensure primary and secondary coordinates, dimension, and `ContainerType.CHEST` are properly assigned to `ContainerContext`
  - [x] Ensure `AbstractContainerMenuMixin` captures 54-slot snapshots and logs deltas across both block positions
  - [x] Run `:chestlogger-fabric:test` to verify all tests pass
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) 2d00833


## Phase 2: Hopper Automation Dual-Coordinate Logging (`chestlogger-fabric`) [checkpoint: fb5f2b0]
- [x] Task: (TDD Red) Add unit tests for double chest hopper automation transfers d538854
  - [x] Write tests simulating hopper insertion and extraction on `CompoundContainer`
  - [x] Verify transaction entries are generated for both linked block positions
  - [x] Confirm test failure on existing implementation
- [x] Task: (TDD Green) Update `HopperBlockEntityMixin` for dual-coordinate recording fb5f2b0
  - [x] Modify `chestlogger$recordTransfer` to resolve both `container1` and `container2` coordinates when interacting with `CompoundContainer`
  - [x] Emit transaction logs for both positions
  - [x] Run `:chestlogger-fabric:test` to verify
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) fb5f2b0


## Phase 3: Paper 26.2 Parity & Inspection Air-Display Verification (`chestlogger-paper` & `chestlogger-common`) [checkpoint: fd5d933]
- [x] Task: (TDD Red) Add integration test asserting double chest inspection does not produce 'air' entries 40292e8
  - [x] Write tests asserting `QuerySessionManager` and `DisplayRecord` formatting with 54-slot transactions
  - [x] Write Paper double chest interaction test verifying events on both halves
  - [x] Confirm red phase
- [x] Task: (TDD Green) Verify and harden Paper & Common query handling fd5d933
  - [x] Validate `PaperChestEventListener` and `PaperHistoryGuiModel` for 54-slot double chest display
  - [x] Ensure query sessions render real item names and slot numbers 0–53 without air placeholders
  - [x] Run `:chestlogger-common:test` and `:chestlogger-paper:test`
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) fd5d933


## Phase 4: Full Multi-Project Verification & End-to-End Build [checkpoint: fd5d933]
- [x] Task: Execute full clean test suite and build verification b6d97fc
  - [x] Run `./gradlew test` across all modules
  - [x] Run `./gradlew build` across all modules
  - [x] Verify all quality gates per `workflow.md`
- [x] Task: Phase Verification & Checkpoint (Refer to workflow.md) fd5d933

