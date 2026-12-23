package vn.e07.voice;

public class PaneTest {
    public static void main(String[] args) {
        Pane left = new Pane("reader", 0, 0, 0, 562, 800);
        Pane right = new Pane("reader", 0, 562, 0, 1340, 800);
        // Each pane has a scrolling header around a list. Move the list in the requested pane.
        int[] parents = {-1, 0, 1, 1, 3, -1, 5, 6};
        boolean[] scrolls = {false, true, false, true, false, false, true, true};
        assert Pane.scrollTarget(parents, scrolls, -1) == 3 : "outer header consumed the scroll";
        assert Pane.scrollTarget(parents, scrolls, 7) == 7;
        assert Pane.scrollTarget(parents, scrolls, 5) == 7 : "requested right pane lost";
        assert Pane.scrollTarget(parents, scrolls, 4) == 3;
        assert Pane.scrollTarget(new int[]{-1}, new boolean[]{false}, -1) == -1;
        assert left.adjacent(right) && right.adjacent(left) : "navigation pane missing";
        assert !right.adjacent(new Pane("other", 0, 0, 0, 562, 800));
        assert !right.adjacent(new Pane("reader", 1, 0, 0, 562, 800));
        assert !right.adjacent(new Pane("reader", 0, 0, 0, 900, 800));
        assert !right.adjacent(new Pane("reader", 0, 0, 0, 562, 300));
        assert !right.adjacent(new Pane("reader", 0, 0, 0, 400, 800));
    }
}
