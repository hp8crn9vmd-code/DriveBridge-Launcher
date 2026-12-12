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
3. **Mode model** ([PR #22](https://github.com/hp8crn9vmd-code/DriveBridge-Launcher/pull/22), merged as `45c93b7`). `core/WorkspaceMode` names the six plan modes over the existing composition and adds no capability:

   | Mode | Reported when | Available when |
   | --- | --- | --- |
   | Minimal | Home with no placed application | Always |
   | Full App | One placed application, whole content area | An application is placed |
   | Dual Apps | A split pair whose apps and ratio were observed | The host reports split support |
   | App + Catalog | A placed application beside the catalog at host-confirmed bounds | The host reports catalog support and an application is placed |
   | App + Widgets | A placed application beside the music widget column | The measured viewport affords the column and an application is placed |
   | Custom Workspace | Never (a restored workspace presents as its own mode) | Always available to save; restore checks each capability (EV-219) |

   - A requested but unconfirmed split or catalog is a transition, never a mode.
   - The launcher logs the mode name on change for diagnostics, with no application identity.
   - Evidence: `WorkspaceModeTest` (4 tests, including that Custom is never reported); local unit tests 179/0 and `assembleDebug`.
   - **Owner questions.**
     - The plan does not define Minimal or Custom Workspace. Minimal is interpreted here as the home with no placed application.
     - Custom Workspace has no user-defined layout model, so it is reported as not implemented rather than presented. It needs an owner definition before work starts.
     - App + Widgets currently means the music column only; the home widget editor does not place widgets beside an application.
4. **Paired runtime** (resize, touches, edges, orientations, reconnect) in the release-candidate batch.
5. **Acceptance review.** Interim review below; the final review follows step 4.

## Interim acceptance review (2026-12-12, EV-216)

This is not a completion claim. DB-P09 stays IN_PROGRESS. Steps 1–3 have unit and build evidence only. Per the owner decision, no emulator, device or vehicle run was made for them.

| Issue #3 criterion | Status | Evidence | Open |
| --- | --- | --- | --- |
| Paired runtime tests for resize and touches | Not met on this main | Earlier paired API36 runs passed the split, reconnect and catalog gates on older mains (`LAUNCHER_COMPETITIVE_PLAN.md`, L01). They did not cover divider resize or touch mapping | Paired run on the release candidate |
| 100 resizes, and all edge and orientation transitions | Geometry level only | `WorkspaceMatrixTest`: 101 ratios × 4 edges × 10 projections × 5 scales, and 1,280 edge and orientation transitions (PR #20) | The same counts as runtime operations against the host |
| Task continuity and reconnect | Partial, earlier build | Observed resume record and `SplitResumePolicy` (unit); earlier paired reconnect gates passed | Continuity is not measured; rerun on the release candidate |
| Commits, runs, results and limitations recorded | Met so far | Preflight steps 1–3; host ledger EV-214 to EV-216 | — |

Plan items (section 10):

| Plan item | State |
| --- | --- |
| Six modes | Named over the observed composition (PR #22). Five can be presented. Custom Workspace is not implemented. Minimal is an interpretation |
| All dock edges | Present. Geometry is checked on all four edges (PR #20) |
| Saved app pairs | Present (PR #21), unit-tested; the launch path is unchanged |
| Configurable ratios | Split 25–75 % in five steps; catalog ratio through the shared SDK |
| Live app beside a responsive catalog | Present at host-confirmed bounds; geometry is checked on every edge |
| Direct divider drag, bounded rate, observed bounds | The catalog divider applies on release with stale-gesture guards. Continuous resize is a future task, as the plan says. The split divider has no drag |
| Transitions without unnecessary relaunch, and restore | Staged split, observed confirmation and short-reconnect restore exist. Relaunch count is not measured |
| Catalog controls accessible and correct under scaling | Geometry is correct across 5 scales; accessibility is not reviewed |

Open items, in order:
1. Owner definitions of Minimal and Custom Workspace, and whether App + Widgets should include more than the music column. Decided (EV-218); Custom Workspace built (EV-219).
2. A decision on whether the split divider needs direct drag in this phase. The plan names direct divider drag, and only the catalog has it. Decided (EV-218): in-place resize without relaunch; a direct drag is host-dependent.
3. An accessibility review of the catalog controls under scaling. Done by code review (EV-217); the divider touch band is decided and widened (EV-218).
4. The paired runtime: resize, touches, edges, orientations, continuity and reconnect in the release-candidate batch.
5. Final acceptance review.

## Catalog accessibility review (2026-12-12, EV-217)

This is a code review of the catalog controls; no TalkBack, keyboard or font-scale run was made.

| Finding | Severity | Action |
| --- | --- | --- |
| The size slider committed only after a touch gesture. TalkBack adjust actions, keyboard and D-pad changed the label but never applied the ratio, so non-touch users could not resize and the shown value was wrong | Defect | Fixed. A non-touch change is committed 600 ms after input settles, through `CatalogResizeGate.discrete`: enabled configuration only, never during a touch gesture, range 250–750, not the applied value. Otherwise the slider returns to the applied value |
| A keyboard or D-pad step moved the slider by 0.1 percentage point (500 steps) | Usability | Fixed. The step is now 5 percentage points |
| The divider is drag-only but was announced as "Drag to resize" to screen readers | Usability | Fixed. It is hidden from accessibility services. The slider, shown at the same time, is the equivalent |
| The divider's touch band is 24 dp, below the 48 dp target guidance | Fixed (EV-218) | Widening it takes 24 dp from the catalog or overlaps catalog items. Needs an owner choice; the 48 dp slider remains available |
| The divider's drag preview is 18 sp text in a 24 dp band and may clip at large font scales | Open, cosmetic | Visual only during a drag; not measured |
| The slider is 48 dp high and has a content description and a value label | Meets guidance | — |
| Geometry under 5 launcher/host scales | Correct (PR #20) | — |

Evidence: two new `CatalogResizeGateTest` cases; local unit tests 181/0 and `assembleDebug`. The settle timer and the view wiring are UI code and are not unit-tested. A TalkBack and keyboard run belongs to the release-candidate batch.

## Decisions (2026-12-12, EV-218)

The owner delegated the open questions with the instruction to choose what is best for the user experience. The decisions:

| Question | Decision | Reason |
| --- | --- | --- |
| Minimal | The launcher home with no placed application (dock and home widgets) | Matches the existing composition; no new capability |
| Custom Workspace | A user-saved workspace (dock edge, mode, apps and ratio) restored in one action. It extends saved app pairs | Reuses the observed split, catalog and edge paths. Until it is built, it stays not implemented |
| App + Widgets | The music widget column beside an application, for now | Widgets beside an application need host geometry the shared SDK does not offer |
| Divider touch band | 48 dp touch target drawn as a 24 dp strip. The extra area overlaps only the drawer's 16 dp padding, so the catalog loses 8 dp and no control is covered | Meets target guidance without hiding catalog content |
| Split divider drag | Not feasible in the launcher: the host's two panes cover the content and the launcher has no surface between them. Instead, holding the split control while a pair is observed offers "Change window sizes", which requests only the new layout and launches no app | Gives ratio changes without relaunch. A direct drag needs a host-provided handle and is recorded as host-dependent |

Implementation (this change):
- `CatalogDividerBand` with tests: a touch target of at least 48 dp; overlap never more than the catalog padding.
- `resizeSplit`:
  - requires an observed pair;
  - sets the pair unconfirmed until the host reports the new ratio;
  - restores the previous ratio if the host declines;
  - records the saved pair with the new ratio once observed.

  If the host never reports the new ratio, the existing 20 s verification ends two-app mode, as for any unconfirmed split.
- Evidence: two new `CatalogDividerBandTest` cases; local unit tests 183/0 and `assembleDebug`. The resize path and the band layout are UI code and are not unit-tested; runtime is in the release-candidate batch.

## Custom Workspace (2026-12-12, EV-219)

Built to the EV-218 decision.

Storage, `core/SavedWorkspaces`:
- up to 6 workspaces, most recent first, in a versioned form (`v1`);
- each holds the dock edge (−1 legacy, 0–3), a presentable mode, its applications and the split or catalog ratio;
- corrupt lines, unknown modes and invalid mode/app/ratio combinations are dropped;
- the same layout is replaced, with its ratio updated.

Restore, `core/WorkspaceRestore`, one observed step at a time:
1. Exit a different split if needed.
2. Set the dock edge and wait for host confirmation.
3. Then, depending on the mode:
   - Minimal: show home.
   - Full App or App + Widgets: launch or reveal the application. An application that is already placed is revealed, not relaunched.
   - App + Catalog: open the catalog at the saved ratio and wait for confirmed bounds.
   - Two Apps: request the saved pair and ratio through the observed split path.

Restore rules:
- Each step is issued once. A step that ends without reaching its target fails the restore instead of retrying.
- The restore waits while a split, reset, launch or edge request is pending.
- Unsupported host capabilities fail.
- The restore is bounded to 45 s, owned by one session, cancelled on stop, and superseded by any deliberate dock action.

User interface:
- The dock menu has "Workspaces" (restore, or remove) and "Save this workspace".
- Saving is refused while a layout is unconfirmed or a restore is running.
- Workspaces whose apps are uninstalled are hidden, not deleted.
- Labels use the mode, application names, ratio and dock edge. There is no free-text input on the car screen.

`WorkspaceMode.CUSTOM` availability is now AVAILABLE, and the unused NOT_IMPLEMENTED value is removed.

Evidence: `SavedWorkspacesTest` (4 tests) and `WorkspaceRestoreTest` (9 scenarios: edge then catalog, busy, rejected edge, unsupported edge, pair exchange and ratio check, failed split, catalog close without relaunch, rejected launch, Minimal, unsupported capabilities); local unit tests 196/0 and `assembleDebug`.

Limitations:
- The activity wiring (step execution, timers, dialogs) is UI code and is not unit-tested. Runtime is in the release-candidate batch.
- App + Widgets restore sets the music column preference; the column appears only where the measured viewport affords it.
