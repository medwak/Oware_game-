import com.isaac.oware.*;
import java.util.*;

public class EngineTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static Engine at(int turn, int... p) {
        Engine e = new Engine();
        int sum = 0;
        for (int i = 0; i < 12; i++) sum += e.pits[i] = p[i];
        e.store[0] = (48 - sum) / 2; e.store[1] = 48 - sum - e.store[0]; e.turn = turn;
        return e;
    }
    public static void main(String[] args) {
        Engine e = at(0, 0,0,0,0,0,3, 1,2,1,4,4,4);   // chain capture of 2,3,2
        int before = e.store[0]; e.play(5);
        check(e.store[0] - before == 7 && e.pits[6] + e.pits[7] + e.pits[8] == 0, "chain capture");
        e = at(0, 1,0,0,0,0,2, 1,1,0,0,0,0);          // grand slam takes nothing
        before = e.store[0]; e.play(5);
        check(e.store[0] == before && e.pits[6] == 2 && e.pits[7] == 2, "grand slam");
        e = at(0, 1,0,0,0,0,2, 0,0,0,0,0,0);          // must feed
        check(!e.isLegal(0) && e.isLegal(5), "feeding");
        e = at(0, 14,0,0,0,0,0, 4,4,4,4,4,4); e.play(0);
        check(e.pits[0] == 0 && e.pits[1] >= 1, "skip origin");

        Random r = new Random(1);
        for (int g = 0; g < 20000; g++) {
            Engine x = new Engine();
            int n = 0;
            while (!x.over) {
                List<Integer> m = x.legalMoves();
                x.play(m.get(r.nextInt(m.size())));
                int sum = x.store[0] + x.store[1];
                for (int v : x.pits) sum += v;
                check(sum == 48, "seed count");
                check(++n < 5000, "game never ends");
            }
        }
        for (int level = 1; level <= 2; level++) {
            int wins = 0; long worst = 0;
            for (int g = 0; g < 40; g++) {
                Engine x = new Engine();
                int me = g % 2;
                while (!x.over) {
                    List<Integer> m = x.legalMoves();
                    long t = System.nanoTime();
                    int move = x.turn == me ? Ai.choose(x, level) : m.get(r.nextInt(m.size()));
                    worst = Math.max(worst, (System.nanoTime() - t) / 1000000);
                    x.play(move);
                }
                if (x.winner() == me) wins++;
            }
            System.out.println("level " + level + " beat random " + wins + "/40, slowest move " + worst + " ms");
        }
        System.out.println("ALL RULE TESTS PASSED");
    }
}
