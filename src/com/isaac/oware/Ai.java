package com.isaac.oware;

import java.util.List;
import java.util.Random;

/** Alpha-beta computer player. Level 0 = easy, 1 = medium, 2 = hard. */
public class Ai {
    private static final int[] DEPTH = {2, 5, 11};
    private static final Random RANDOM = new Random();

    public static int choose(Engine game, int level) {
        List<Integer> moves = game.legalMoves();
        if (level == 0 && RANDOM.nextInt(100) < 40) return moves.get(RANDOM.nextInt(moves.size()));
        int me = game.turn;
        int best = moves.get(0);
        int bestScore = Integer.MIN_VALUE;
        int ties = 0;
        for (int m : moves) {
            Engine next = game.copy();
            next.play(m);
            int alpha = bestScore == Integer.MIN_VALUE ? -100000 : bestScore - 1;
            int score = search(next, DEPTH[level] - 1, alpha, 100000, me);
            if (score > bestScore) {
                bestScore = score;
                best = m;
                ties = 1;
            } else if (score == bestScore && RANDOM.nextInt(++ties) == 0) {
                best = m;
            }
        }
        return best;
    }

    private static int search(Engine g, int depth, int alpha, int beta, int me) {
        if (g.over) {
            int w = g.winner();
            if (w < 0) return 0;
            int margin = g.store[me] - g.store[1 - me];
            return (w == me ? 10000 : -10000) + margin;
        }
        if (depth <= 0) return evaluate(g, me);
        boolean max = g.turn == me;
        int best = max ? -100000 : 100000;
        for (int m : g.legalMoves()) {
            Engine next = g.copy();
            next.play(m);
            int s = search(next, depth - 1, alpha, beta, me);
            if (max) {
                best = Math.max(best, s);
                alpha = Math.max(alpha, s);
            } else {
                best = Math.min(best, s);
                beta = Math.min(beta, s);
            }
            if (alpha >= beta) break;
        }
        return best;
    }

    private static int evaluate(Engine g, int me) {
        int score = (g.store[me] - g.store[1 - me]) * 10;
        for (int i = 0; i < 12; i++) {
            int sign = i / 6 == me ? 1 : -1;
            int n = g.pits[i];
            if (n == 1 || n == 2) score -= sign * 2;   // exposed to capture
            if (n == 0) score -= sign;
            if (n >= 12) score += sign * 3;            // large "kroo" house
        }
        return score;
    }
}
