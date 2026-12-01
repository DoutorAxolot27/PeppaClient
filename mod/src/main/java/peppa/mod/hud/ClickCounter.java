package peppa.mod.hud;

import java.util.ArrayDeque;
import java.util.Deque;

/** Conta os cliques do último segundo (esquerdo e direito), para o CPS. */
final class ClickCounter {
    private final Deque<Long> left = new ArrayDeque<Long>();
    private final Deque<Long> right = new ArrayDeque<Long>();

    void click(int button) {
        long now = System.currentTimeMillis();
        if (button == 0) left.addLast(now);
        else if (button == 1) right.addLast(now);
    }

    int left() {
        return count(left);
    }

    int right() {
        return count(right);
    }

    private static int count(Deque<Long> d) {
        long limit = System.currentTimeMillis() - 1000;
        while (!d.isEmpty() && d.peekFirst() < limit) d.pollFirst();
        return d.size();
    }
}
