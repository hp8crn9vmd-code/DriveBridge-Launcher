# B14 continuous eight-hour projection soak

Status: prepared, not executed. GitHub-hosted jobs have a six-hour execution limit (https://docs.github.com/en/actions/reference/limits). Two shorter jobs cannot satisfy continuous operation.

The manual workflow in this QA branch targets a dedicated disposable Linux x64 self-hosted runner labelled `drivebridge-isolated-soak`. Do not attach a persistent personal machine or expose signing credentials to public repository workflows. Use an isolated ephemeral VM with Android SDK, JDK 21, Gradle prerequisites, KVM acceleration, sufficient disk and network access; restrict runner access to trusted reviewed workflow execution. A private QA mirror or dedicated local execution is preferable if repository-level isolation cannot be enforced. No runner has been provisioned by this change. The workflow must be made available for manual dispatch in a trusted repository/default branch before dispatch is possible.

Exact production revisions: Launcher fbeb1fd25eb4eb1c95762bbc5e6aa6411276476d; host 014c5f01a7e1b565e5703685c82b0364508a1325. The temporary checkout patch changes only host instrumentation and QA shell; no production changes.

Acceptance: at least 28,800,000 ms continuous monotonic elapsed time in one scene; at least 5,600 valid observations (5-second target cadence); at least 479 visible verified minute-spaced touch responses; preserved task/display, registered children, confirmed ratio, fixture state, bounded gaps and no observed fallback; original functional gates retained. CSV and log evidence required. No split-session substitution. Static fixture projection is not proof of physical USB, video FPS, audio, thermal or memory-drift acceptance.

Do not mark B14 passed until actual runtime evidence is reviewed. First use B13 results to validate the common soak harness. No automatic push trigger.
