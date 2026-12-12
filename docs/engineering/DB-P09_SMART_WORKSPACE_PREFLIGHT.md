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
| Modes | `WorkspaceRenderPlan` presents MAIN_ONLY, MUSIC_LEFT/RIGHT (app + music widget) and CATALOG (app + catalog). A host split pair gives two apps | No named six-mode model (addressed in step 3). Minimal and Custom Workspace are not defined by the plan |
| Dock edges | `Prefs.dockEdge` −1 (legacy bottom) and 0–3. Host-observed bounds are confirmed by `WorkspaceConfirmation` against the shared SDK | — |
| Ratios | `Prefs.splitRatio` 250–750. Catalog ratio through the shared `CatalogWorkspace` | — |
| Saved app pairs | One resume pair (`resume_first/second/ratio`) after an observed split | No user-saved list of pairs (addressed in step 2) |
| Divider drag | Catalog slider with stale-gesture guards (`CatalogResizeGate`, `CatalogDrag`) applied on release | Continuous resize is an explicit future task (plan) |
| Transitions and restore | `SplitResumePolicy`, `BackFallbackGate`, session guards (L01) | Task continuity not measured |
| Runtime evidence | Earlier paired API36 runs (see `LAUNCHER_COMPETITIVE_PLAN.md`, DB-P13 evidence) | Not repeated on this main |

Shared SDK geometry (`profile-sdk`, `WorkspaceBounds`, `CatalogWorkspace`) is exact and shared with the host, and is not changed in this phase.

## Steps

1. **Geometry matrix** ([PR #20](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/20), merged as `1e16e32`). `WorkspaceMatrixTest` covers:
   - 10 projections (landscape, portrait and square) × 5 launcher/host scales × 4 edges × 101 ratios: 20,200 layouts. Each layout must tile the screen and content, keep each pane at least 128 px and move the divider monotonically. The launcher's confirmation accepts the exact host bounds, single and split.
   - Any one-pixel disagreement, another edge or another ratio is rejected.
   - 1,280 edge and orientation transitions keep the requested share within one pixel.
   - App + catalog tiling on every edge and side across 101 ratios.

   A mutation (rounding the host conversion up instead of down) is caught only with the remainder scales 4/3 and 5/3, which were added for that reason.
2. **Saved app pairs** ([PR #21](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/21), merged as `5cbfa00`). `core/SavedPairs`:
   - stores at most 8 ordered pairs (first window, second window, first-window share 250–750), most recent first;
   - uses a versioned form (`v1`); unknown versions, malformed lines, same-package pairs, out-of-range ratios and duplicates are dropped, never thrown;
   - re-saving a pair moves it to the front and updates its ratio; a full list evicts the oldest.

   Launcher behavior:
   - Hold the split control. When saved pairs whose two apps are installed exist, a list offers them, plus "New pair…" and "Remove a saved pair…". Otherwise the existing new-pair dialog opens.
   - A saved pair sets its ratio and goes through the existing `requestSplit` path (staged layout, first and second pane launches, observation).
   - A pair is saved only when the host observes exactly the requested apps and ratio after a user choice. Restores, failures and resets never save. Uninstalled apps are hidden, not deleted.

   Evidence: `SavedPairsTest` (8 tests); local unit tests 175/0 and `assembleDebug`. The dialog and the observation hook are UI code and are not unit-tested; the paired runtime check is in the release-candidate batch.
3. **Mode model (this change).** `core/WorkspaceMode` names the six plan modes over the existing composition and adds no capability:

   | Mode | Reported when | Available when |
   | --- | --- | --- |
   | Minimal | Home with no placed application | Always |
   | Full App | One placed application, whole content area | An application is placed |
   | Dual Apps | A split pair whose apps and ratio were observed | The host reports split support |
   | App + Catalog | A placed application beside the catalog at host-confirmed bounds | The host reports catalog support and an application is placed |
   | App + Widgets | A placed application beside the music widget column | The measured viewport affords the column and an application is placed |
   | Custom Workspace | Never | Not implemented |

   - A requested but unconfirmed split or catalog is a transition, never a mode.
   - The launcher logs the mode name on change for diagnostics, with no application identity.
   - Evidence: `WorkspaceModeTest` (4 tests, including that Custom is never reported); local unit tests 179/0 and `assembleDebug`.
   - **Owner questions.**
     - The plan does not define Minimal or Custom Workspace. Minimal is interpreted here as the home with no placed application.
     - Custom Workspace has no user-defined layout model, so it is reported as not implemented rather than presented. It needs an owner definition before work starts.
     - App + Widgets currently means the music column only; the home widget editor does not place widgets beside an application.
4. **Paired runtime** (resize, touches, edges, orientations, reconnect) in the release-candidate batch.
5. **Acceptance review.**
