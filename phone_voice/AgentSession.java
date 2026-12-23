package vn.e07.voice;

import java.util.LinkedHashSet;

/** Process-local UI subscriptions. All calls run on the Android main thread. */
final class AgentSession {
    enum Phase { IDLE, OBSERVING, THINKING, EXECUTING, VERIFYING, WAITING, DONE, STOPPED }
    interface Listener { void render(State state); }
    static final class State {
        final long task, sequence, step;
        final int generation;
        final Phase phase;
        final String message;

        State(long task, long sequence, int generation, long step, Phase phase, String message) {
            this.task = task;
            this.sequence = sequence;
            this.generation = generation;
            this.step = step;
            this.phase = phase;
            this.message = message;
        }

        boolean running() {
            return phase != Phase.IDLE && phase != Phase.DONE && phase != Phase.STOPPED;
        }
    }

    private State latest = new State(0, 0, 0, 0, Phase.IDLE, "");
    private final LinkedHashSet<Listener> listeners = new LinkedHashSet<>();

    String statusOr(String fallback) {
        return latest.phase == Phase.IDLE ? fallback : latest.message;
    }

    void attach(Listener listener) {
        if (listeners.add(listener)) listener.render(latest);
    }
    void detach(Listener listener) { listeners.remove(listener); }

    boolean start(int generation) {
        if (latest.running()) return false;
        emit(new State(latest.task + 1, latest.sequence + 1, generation, 0,
                Phase.OBSERVING, "Đã nhận yêu cầu"));
        return true;
    }

    void publish(int generation, long step, Phase phase, String message) {
        if (!latest.running() || generation < latest.generation || step < latest.step) return;
        emit(new State(latest.task, latest.sequence + 1, generation, step, phase, message));
    }

    private void emit(State state) {
        latest = state;
        for (Listener listener : new LinkedHashSet<>(listeners)) listener.render(state);
    }
}
