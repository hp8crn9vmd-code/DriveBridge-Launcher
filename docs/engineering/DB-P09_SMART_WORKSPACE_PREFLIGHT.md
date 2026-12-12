# DB-P09 Smart Workspace — preflight

Status: IN_PROGRESS (2026-12-12). Tracking: [DriveBridge-Launcher #3](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/issues/3). Plan: [MASTER_PLAN](https://github.com/hp8crn9vmd-code/DriveBridge/blob/main/docs/engineering/MASTER_PLAN.md) section 10.

## Scope (issue #3, plan section 10)

- Six modes: Minimal, Full App, Dual Apps, App + Catalog, App + Widgets and Custom Workspace.
- All dock edges.
- Saved app pairs and configurable ratios.
- A live app beside a responsive catalog.
- Divider drag with a bounded rate and observed bounds.
- Transitions without unnecessary task relaunch, and restore.

Acceptance:
- Paired runtime tests for resize and touches.
- 100 resizes, and all edge and orientation transitions.
- Task continuity and reconnect.
- Exact commits, runs, results and limitations recorded.

The owner deferred emulator runs to the release-candidate batch (2026-12-11). Steps here are unit and build evidence until then.

## Inventory on main 3e682de (not completion)

| Plan item | Present | Gap |
| --- | --- | --- |
| Modes | `WorkspaceRenderPlan` presents MAIN_ONLY, MUSIC_LEFT/RIGHT (app + music widget) and CATALOG (app + catalog). A host split pair gives two apps | No named six-mode model. Minimal and Custom Workspace are not defined as modes |
| Dock edges | `Prefs.dockEdge` −1 (legacy bottom) and 0–3. Host-observed bounds are confirmed by `WorkspaceConfirmation` against the shared SDK | — |
| Ratios | `Prefs.splitRatio` 250–750. Catalog ratio through the shared `CatalogWorkspace` | — |
| Saved app pairs | One resume pair (`resume_first/second/ratio`) after an observed split | No user-saved list of pairs |
| Divider drag | Catalog slider with stale-gesture guards (`CatalogResizeGate`, `CatalogDrag`) applied on release | Continuous resize is an explicit future task (plan) |
| Transitions and restore | `SplitResumePolicy`, `BackFallbackGate`, session guards (L01) | Task continuity not measured |
| Runtime evidence | Earlier paired API36 runs (see `LAUNCHER_COMPETITIVE_PLAN.md`, DB-P13 evidence) | Not repeated on this main |

Shared SDK geometry (`profile-sdk`, `WorkspaceBounds`, `CatalogWorkspace`) is exact and shared with the host, and is not changed in this phase.

## Steps

1. **Geometry matrix (this change).** `WorkspaceMatrixTest` covers:
   - 10 projections (landscape, portrait and square) × 5 launcher/host scales × 4 edges × 101 ratios: 20,200 layouts. Each layout must tile the screen and content, keep each pane at least 128 px and move the divider monotonically. The launcher's confirmation accepts the exact host bounds, single and split.
   - Any one-pixel disagreement, another edge or another ratio is rejected.
   - 1,280 edge and orientation transitions keep the requested share within one pixel.
   - App + catalog tiling on every edge and side across 101 ratios.

   A mutation (rounding the host conversion up instead of down) is caught only with the remainder scales 4/3 and 5/3, which were added for that reason.
2. **Saved app pairs.** A bounded, versioned list of user-saved pairs with ratio, launched through the existing split path. Not started.
3. **Mode model.** Name the six modes over the existing presentations, without new fake capabilities. Not started.
4. **Paired runtime** (resize, touches, edges, orientations, reconnect) in the release-candidate batch.
5. **Acceptance review.**
