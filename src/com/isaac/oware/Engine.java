package com.isaac.oware;

import java.util.ArrayList;
import java.util.List;

/** Oware (Abapa rules). Pits 0-5 belong to player 0, pits 6-11 to player 1. Pure Java. */
public class Engine {
    public static final int NO_CAPTURE_LIMIT = 100;

    public final int[] pits = new int[12];
    public final int[] store = new int[2];
    public int turn = 0;
    public int quiet = 0;          // moves since the last capture
    public boolean over = false;

    public Engine() {
        for (int i = 0; i < 12; i++) pits[i] = 4;
    }

    public Engine copy() {
        Engine e = new Engine();
        System.arraycopy(pits, 0, e.pits, 0, 12);
        e.store[0] = store[0];
        e.store[1] = store[1];
        e.turn = turn;
        e.quiet = quiet;
        e.over = over;
        return e;
    }

    /** What happened during a move, used for animation. */
    public static class Trace {
        public final List<Integer> sown = new ArrayList<Integer>();
        public final List<Integer> captured = new ArrayList<Integer>();
    }

    private boolean sideEmpty(int player) {
        for (int i = player * 6; i < player * 6 + 6; i++) if (pits[i] > 0) return false;
        return true;
    }

    private boolean reachesOpponent(int pit) {
        // From own pit, seeds reach the other side if there are more than the pits left on this side.
        return pits[pit] > 5 - (pit % 6);
    }

    public boolean isLegal(int pit) {
        if (over || pit < 0 || pit > 11 || pit / 6 != turn || pits[pit] == 0) return false;
        // Feeding rule: a starving opponent must be given seeds.
        return !sideEmpty(1 - turn) || reachesOpponent(pit);
    }

    public List<Integer> legalMoves() {
        List<Integer> moves = new ArrayList<Integer>(6);
        for (int i = turn * 6; i < turn * 6 + 6; i++) if (isLegal(i)) moves.add(i);
        return moves;
    }

    public Trace play(int pit) {
        if (!isLegal(pit)) throw new IllegalArgumentException("Illegal move " + pit);
        Trace t = new Trace();
        int me = turn;
        int seeds = pits[pit];
        pits[pit] = 0;
        int at = pit;
        while (seeds > 0) {
            at = (at + 1) % 12;
            if (at == pit) continue;   // the starting pit stays empty
            pits[at]++;
            seeds--;
            t.sown.add(at);
        }

        // Capture backwards while opponent pits hold 2 or 3.
        List<Integer> take = new ArrayList<Integer>();
        int total = 0;
        for (int p = at; p >= 0 && p / 6 != me && (pits[p] == 2 || pits[p] == 3); p--) {
            take.add(p);
            total += pits[p];
        }
        int opponentSeeds = 0;
        for (int i = (1 - me) * 6; i < (1 - me) * 6 + 6; i++) opponentSeeds += pits[i];
        // Grand slam: taking everything is not allowed, so nothing is captured.
        if (total > 0 && total < opponentSeeds) {
            for (int p : take) pits[p] = 0;
            store[me] += total;
            t.captured.addAll(take);
            quiet = 0;
        } else {
            quiet++;
        }

        turn = 1 - me;
        if (store[0] > 24 || store[1] > 24) {
            over = true;
        } else if ((store[0] == 24 && store[1] == 24) || quiet >= NO_CAPTURE_LIMIT || legalMoves().isEmpty()) {
            sweep();
        }
        return t;
    }

    /** End of game: each player keeps the seeds on their own side. */
    private void sweep() {
        for (int i = 0; i < 12; i++) {
            store[i / 6] += pits[i];
            pits[i] = 0;
        }
        over = true;
    }

    /** -1 for a draw. */
    public int winner() {
        if (store[0] == store[1]) return -1;
        return store[0] > store[1] ? 0 : 1;
    }

    public String save() {
        StringBuilder b = new StringBuilder();
        for (int v : pits) b.append(v).append(',');
        b.append(store[0]).append(',').append(store[1]).append(',').append(turn).append(',').append(quiet);
        return b.toString();
    }

    public static Engine load(String s) {
        try {
            String[] p = s.split(",");
            Engine e = new Engine();
            int sum = 0;
            for (int i = 0; i < 12; i++) sum += e.pits[i] = Integer.parseInt(p[i]);
            e.store[0] = Integer.parseInt(p[12]);
            e.store[1] = Integer.parseInt(p[13]);
            e.turn = Integer.parseInt(p[14]);
            e.quiet = Integer.parseInt(p[15]);
            return sum + e.store[0] + e.store[1] == 48 ? e : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
