package vn.e07.voice;

/** Screen coordinates for two contiguous application windows on one display. */
final class Pane {
    final String pkg;
    final int display, left, top, right, bottom;

    Pane(String pkg, int display, int left, int top, int right, int bottom) {
        this.pkg = pkg;
        this.display = display;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    static int scrollTarget(int[] parents, boolean[] scrolls, int target) {
        // Honour a row or list chosen by the planner. Otherwise descend through the
        // first scroll container, since an outer header can consume scroll actions.
        if (target >= 0 && target < parents.length) {
            for (int i = target; i >= 0; i = parents[i]) {
                if (scrolls[i] && i != target) return i;
                if (scrolls[i]) break;
            }
        }
        int root = target >= 0 && target < parents.length ? target : -1;
        while (root >= 0 && parents[root] >= 0) root = parents[root];
        int chosen = root >= 0 && scrolls[target] ? target : -1;
        for (int i = chosen + 1; i < scrolls.length; i++) {
            if (!scrolls[i]) continue;
            if (chosen < 0) {
                int candidateRoot = i;
                while (parents[candidateRoot] >= 0) candidateRoot = parents[candidateRoot];
                if (root < 0 || root == candidateRoot) chosen = i;
                continue;
            }
            for (int ancestor = parents[i]; ancestor >= 0; ancestor = parents[ancestor]) {
                if (ancestor == chosen) { chosen = i; break; }
            }
        }
        return chosen;
    }

    boolean adjacent(Pane other) {
        return !pkg.isEmpty() && pkg.equals(other.pkg) && display == other.display
                && top == other.top && bottom == other.bottom && bottom > top
                && left < right && other.left < other.right
                && (left == other.right || right == other.left);
    }
}
