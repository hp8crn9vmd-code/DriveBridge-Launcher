package com.drivebridge.launcher.core;

import java.util.Objects;

/**
 * One main-thread transaction for a pair. API v1 cannot move a task to the other pane.
 * Clear the second pane before reopening its app in the first. Every destructive step
 * consumes a unique ticket. Only status reads and an idempotent layout can be repeated.
 */
public final class PaneTransition {
    public enum Action { OPEN, SWAP, EXPAND_FIRST, EXPAND_SECOND }
    public enum Stage {
        CHECK_SOURCE, RELEASE, CHECK_RELEASE, LAYOUT, CHECK_LAYOUT, LAUNCH_FIRST, CHECK_FIRST,
        LAUNCH_SECOND, EXPAND, CHECK_EXPAND, PAIR_REQUESTED, SINGLE, KEEP_SOURCE, UNVERIFIED, FAILED
    }
    public record Status(boolean enabled, boolean visible, String first, String second, int ratio) {}
    public record Ticket(Stage stage, long delayMs, long deadlineMs) {}

    private static final long POLL_MS = 650L; // Host workspace and split reads share a 500 ms limit.
    private final Action action;
    private final SplitSelection source;
    private final SplitSelection goal;
    // Only the main thread advances tickets. The Host worker checks ownership before a queued launch.
    private volatile Ticket current;
    private int retries;

    public PaneTransition(Action action, SplitSelection source, long now) {
        this.action = Objects.requireNonNull(action);
        if (!SavedPairs.valid(source.first(), source.second(), source.ratio()))
            throw new IllegalArgumentException("Invalid pane selection");
        this.source = source;
        // A swap exchanges the apps and leaves the divider where the driver placed it.
        goal = action == Action.SWAP || action == Action.EXPAND_SECOND
                ? new SplitSelection(source.second(), source.first(), source.ratio(), action == Action.SWAP)
                : source;
        current = action == Action.OPEN ? next(Stage.LAYOUT, now) : next(Stage.CHECK_SOURCE, now);
    }

    public SplitSelection source() { return source; }
    public SplitSelection goal() { return goal; }
    public Action action() { return action; }
    public Ticket ticket() { return current; }
    public boolean owns(Ticket ticket) { return ticket != null && current == ticket; }
    public boolean dispatchable(Ticket ticket, long now) {
        return owns(ticket) && now < ticket.deadlineMs()
                && (ticket.stage() == Stage.LAUNCH_FIRST || ticket.stage() == Stage.LAUNCH_SECOND);
    }
    public void cancel() { current = null; }

    private Ticket next(Stage stage, long now) {
        long delay = switch (stage) {
            case CHECK_SOURCE, CHECK_RELEASE, CHECK_LAYOUT, CHECK_FIRST, CHECK_EXPAND -> POLL_MS;
            default -> 0L;
        };
        long timeout = stage == Stage.CHECK_SOURCE ? 5_000L : 20_000L;
        return current = new Ticket(stage, delay, now + timeout);
    }

    private Ticket poll(Ticket ticket) {
        return current = new Ticket(ticket.stage(), POLL_MS, ticket.deadlineMs());
    }

    /** A missing reply after a layout was sent is ambiguous. Never assume the old pair survived. */
    public Ticket expire(Ticket ticket, long now) {
        if (!owns(ticket) || now < ticket.deadlineMs()) return null;
        return next(ticket.stage() == Stage.CHECK_SOURCE ? Stage.UNVERIFIED : Stage.FAILED, now);
    }

    public Ticket acknowledged(Ticket ticket, boolean accepted, long now) {
        if (!owns(ticket)) return null;
        if (now >= ticket.deadlineMs()) return expire(ticket, now);
        return switch (ticket.stage()) {
            case RELEASE -> next(accepted ? Stage.CHECK_RELEASE : Stage.KEEP_SOURCE, now);
            case LAYOUT -> {
                if (!accepted && retries++ < 3) yield poll(ticket);
                yield next(accepted ? Stage.CHECK_LAYOUT : Stage.FAILED, now);
            }
            case LAUNCH_FIRST -> next(accepted ? Stage.CHECK_FIRST : Stage.FAILED, now);
            case LAUNCH_SECOND -> next(accepted ? Stage.PAIR_REQUESTED : Stage.FAILED, now);
            case EXPAND -> next(accepted ? Stage.CHECK_EXPAND : Stage.FAILED, now);
            default -> null;
        };
    }

    public Ticket observed(Ticket ticket, Status state, long now) {
        if (!owns(ticket)) return null;
        if (now >= ticket.deadlineMs()) return expire(ticket, now);
        return switch (ticket.stage()) {
            case CHECK_SOURCE -> {
                // The choices dialog intentionally covers the previously confirmed pair.
                if (state == null || state.first() == null || state.second() == null) yield poll(ticket);
                boolean exact = state.enabled() && source.owns(state.first(), state.second())
                        && state.ratio() == source.ratio();
                yield next(exact ? Stage.RELEASE : Stage.UNVERIFIED, now);
            }
            case CHECK_RELEASE, CHECK_EXPAND -> {
                if (state == null || state.enabled() || state.first() != null || state.second() != null) yield poll(ticket);
                if (ticket.stage() == Stage.CHECK_EXPAND || action == Action.EXPAND_FIRST)
                    yield next(Stage.SINGLE, now);
                yield next(Stage.LAYOUT, now);
            }
            case CHECK_LAYOUT, CHECK_FIRST -> {
                if (state == null || !state.enabled() || !state.visible() || state.ratio() != goal.ratio())
                    yield poll(ticket);
                if (!goal.first().equals(state.first())) {
                    if (ticket.stage() == Stage.CHECK_FIRST) yield poll(ticket);
                    if (samePackage(goal.first(), state.second())) yield next(Stage.FAILED, now);
                    yield next(Stage.LAUNCH_FIRST, now);
                }
                if (action == Action.EXPAND_SECOND) yield next(Stage.EXPAND, now);
                // Returning from an expanded first pane can reuse its observed task.
                yield next(goal.second().equals(state.second()) ? Stage.PAIR_REQUESTED : Stage.LAUNCH_SECOND, now);
            }
            default -> null;
        };
    }

    private static boolean samePackage(String component, String other) {
        return other != null && other.startsWith(component.substring(0, component.indexOf('/') + 1));
    }
}
