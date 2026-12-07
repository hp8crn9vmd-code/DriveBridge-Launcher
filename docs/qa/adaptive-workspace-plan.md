# Adaptive workspace 0.3.0 — first implementation

Baseline: signed Launcher 0.2.0, DriveBridge 0.6.20. The existing host contract reserves a 30% side column and a bottom dock. Do not claim four-edge support yet.

This change measures the viewport and density before reserving optional music space. Narrow, square and portrait layouts use full content width. The bottom dock targets 48 or 56 dp and remains bounded by the host's 96 dp / 20% limit. Both the local layout and host request use the same effective music decision. The existing split, ownership, input and recovery contract is unchanged.

Acceptance: pure geometry tests across 210 viewport/density combinations; build and existing unit tests; next, verify actual projection and touch with the matching host before publication. A separate, negotiated SDK extension is required for arbitrary dock edges and explicit applied bounds. No comparison benchmark or physical-car validation is claimed.
