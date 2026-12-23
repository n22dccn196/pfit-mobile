package vn.e07.voice;

import java.util.ArrayList;

public class AgentSessionTest {
    public static void main(String[] args) {
        AgentSession s = new AgentSession();
        ArrayList<AgentSession.State> events = new ArrayList<>();
        AgentSession.Listener ui = events::add;
        s.attach(ui);
        assert s.start(3);
        assert !s.start(4);
        s.publish(3, 1, AgentSession.Phase.THINKING, "GPU");
        s.publish(3, 0, AgentSession.Phase.OBSERVING, "stale step");
        assert events.size() == 3;
        s.detach(ui);
        s.publish(4, 1, AgentSession.Phase.WAITING, "permission");
        s.publish(3, 2, AgentSession.Phase.DONE, "late");
        s.attach(ui);
        AgentSession.State current = events.get(3);
        assert current.message.equals("permission") && current.generation == 4;
        assert current.task == events.get(1).task && current.sequence > events.get(2).sequence;
        s.publish(4, 2, AgentSession.Phase.DONE, "result");
        s.publish(4, 3, AgentSession.Phase.THINKING, "late");
        assert events.size() == 5;
        s.detach(ui);
        s.attach(ui);
        assert events.get(5).message.equals("result");
        assert s.statusOr("Ready").equals("result");
        assert s.start(5);
        assert events.get(6).task != current.task;
        s.publish(4, 4, AgentSession.Phase.DONE, "old");
        assert events.size() == 7;
    }
}
