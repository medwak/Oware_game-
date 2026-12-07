package com.isaac.oware;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** All screens (menu, rules, game) drawn on one canvas. */
public class GameView extends View {
    public interface Host {
        void sound(boolean capture);
        String read(String key);
        void write(String key, String value);
    }

    private static final int MENU = 0, GAME = 1, RULES = 2;
    private static final int TWO_PLAYERS = -1;
    private static final int GOLD = 0xFFF2C14E, CREAM = 0xFFF6EBD9, MUTED = 0xFFBFA98C;

    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Button> buttons = new ArrayList<Button>();
    private final List<Engine> history = new ArrayList<Engine>();
    private final RectF[] pit = new RectF[12];
    private final RectF[] storeRect = {new RectF(), new RectF()};
    private final RectF board = new RectF();

    private int screen = MENU;
    private Engine game = new Engine();
    private int level = TWO_PLAYERS;           // otherwise 0..2 against the computer
    private boolean soundOn = true;
    private boolean busy = false;              // animating or computer thinking
    private int generation = 0;                // cancels stale animations and AI results
    private final int[] shownPits = new int[12];
    private final int[] shownStore = new int[2];
    private int highlight = -1;
    private int lastMove = -1;
    private String notice = "";

    private static class Button {
        final RectF area;
        final Runnable action;
        Button(RectF area, Runnable action) {
            this.area = area;
            this.action = action;
        }
    }

    public GameView(Context context, Host host) {
        super(context);
        this.host = host;
        for (int i = 0; i < 12; i++) pit[i] = new RectF();
        soundOn = !"off".equals(host.read("sound"));
        sync();
    }

    // ---------------------------------------------------------------- game flow

    private void sync() {
        System.arraycopy(game.pits, 0, shownPits, 0, 12);
        shownStore[0] = game.store[0];
        shownStore[1] = game.store[1];
    }

    public void stop() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        busy = false;
        highlight = -1;
    }

    private void start(Engine g, int newLevel) {
        stop();
        game = g;
        level = newLevel;
        history.clear();
        lastMove = -1;
        notice = "";
        screen = GAME;
        sync();
        save();
        maybeComputer();
        invalidate();
    }

    private void save() {
        host.write("game", game.over ? "" : level + ";" + game.save());
    }

    private Engine savedGame() {
        String s = host.read("game");
        if (s == null || s.indexOf(';') < 0) return null;
        return Engine.load(s.substring(s.indexOf(';') + 1));
    }

    private void resume() {
        Engine g = savedGame();
        if (g == null) return;
        String s = host.read("game");
        start(g, Integer.parseInt(s.substring(0, s.indexOf(';'))));
    }

    private boolean computerTurn() {
        return level != TWO_PLAYERS && game.turn == 1 && !game.over;
    }

    private void maybeComputer() {
        if (!computerTurn()) return;
        busy = true;
        final int gen = generation;
        final Engine snapshot = game.copy();
        final int lvl = level;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int move = Ai.choose(snapshot, lvl);
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (gen == generation) move(move);
                    }
                }, 500);
            }
        }).start();
    }

    private void move(final int from) {
        busy = true;
        notice = "";
        lastMove = from;
        final int gen = generation;
        final int mover = game.turn;
        sync();
        final Engine after = game.copy();
        final Engine.Trace trace = after.play(from);
        highlight = from;
        shownPits[from] = 0;
        invalidate();

        long delay = 260;
        for (final int p : trace.sown) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (gen != generation) return;
                    shownPits[p]++;
                    highlight = p;
                    if (soundOn) host.sound(false);
                    invalidate();
                }
            }, delay);
            delay += 230;
        }
        for (final int p : trace.captured) {
            delay += 300;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (gen != generation) return;
                    shownStore[mover] += shownPits[p];
                    shownPits[p] = 0;
                    highlight = p;
                    if (soundOn) host.sound(true);
                    invalidate();
                }
            }, delay);
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (gen != generation) return;
                game = after;
                busy = false;
                highlight = -1;
                sync();
                save();
                maybeComputer();
                invalidate();
            }
        }, delay + 300);
    }

    private void undo() {
        if (history.isEmpty() || (busy && !game.over)) return;
        stop();
        game = history.remove(history.size() - 1);
        lastMove = -1;
        notice = "";
        sync();
        save();
        invalidate();
    }

    /** Returns false when the app should close. */
    public boolean back() {
        if (screen == MENU) return false;
        openMenu();
        return true;
    }

    private void openMenu() {
        stop();
        sync();
        screen = MENU;
        invalidate();
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return false;
        float x = e.getX(), y = e.getY();
        for (int i = buttons.size() - 1; i >= 0; i--) {
            if (buttons.get(i).area.contains(x, y)) {
                buttons.get(i).action.run();
                invalidate();
                return true;
            }
        }
        if (screen != GAME || busy || game.over) return true;
        for (int i = 0; i < 12; i++) {
            if (!pit[i].contains(x, y)) continue;
            if (game.isLegal(i)) {
                history.add(game.copy());
                move(i);
            } else if (i / 6 != game.turn) {
                notice = "Pick a house on your own side";
            } else if (game.pits[i] == 0) {
                notice = "That house is empty";
            } else {
                notice = "You must give your opponent seeds";
            }
            invalidate();
        }
        return true;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        buttons.clear();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xFF3A2416, 0xFF150C07, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
        if (screen == MENU) drawMenu(c, w, h);
        else if (screen == RULES) drawRules(c, w, h);
        else drawGame(c, w, h);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, boolean bold) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(s, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    private void button(Canvas c, String label, float cx, float cy, float bw, float bh, boolean primary, Runnable action) {
        RectF r = new RectF(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(primary ? GOLD : 0xFF5A3A24);
        c.drawRoundRect(r, bh / 2, bh / 2, paint);
        text(c, label, cx, cy, bh * 0.42f, primary ? 0xFF2A1708 : CREAM, true);
        buttons.add(new Button(r, action));
    }

    private void drawMenu(Canvas c, float w, float h) {
        text(c, "OWARE", w / 2, h * 0.14f, h * 0.15f, GOLD, true);
        text(c, "The African stone game", w / 2, h * 0.26f, h * 0.05f, MUTED, false);
        float bw = w * 0.34f, bh = h * 0.12f, left = w * 0.31f, right = w * 0.69f;
        button(c, "Two players", left, h * 0.41f, bw, bh, true, new Runnable() {
            public void run() { start(new Engine(), TWO_PLAYERS); }
        });
        String[] names = {"Computer: Easy", "Computer: Medium", "Computer: Hard"};
        for (int i = 0; i < 3; i++) {
            final int lvl = i;
            button(c, names[i], right, h * (0.41f + 0.15f * i), bw, bh, false, new Runnable() {
                public void run() { start(new Engine(), lvl); }
            });
        }
        if (savedGame() != null) {
            button(c, "Continue game", left, h * 0.56f, bw, bh, false, new Runnable() {
                public void run() { resume(); }
            });
        }
        button(c, "How to play", left, h * 0.71f, bw, bh, false, new Runnable() {
            public void run() { screen = RULES; }
        });
        button(c, soundOn ? "Sound: On" : "Sound: Off", w / 2, h * 0.89f, w * 0.22f, h * 0.1f, false, new Runnable() {
            public void run() {
                soundOn = !soundOn;
                host.write("sound", soundOn ? "on" : "off");
            }
        });
    }

    private void drawRules(Canvas c, float w, float h) {
        text(c, "How to play", w / 2, h * 0.09f, h * 0.08f, GOLD, true);
        String[] lines = {
                "Each player owns the 6 houses on their side. Every house starts with 4 seeds.",
                "On your turn, pick up all seeds from one of your houses.",
                "Drop them one by one into the next houses, anticlockwise.",
                "With 12 or more seeds, the starting house is skipped.",
                "If your last seed makes 2 or 3 in an opponent's house, you capture them,",
                "plus any unbroken run of 2s and 3s just before it on their side.",
                "If your opponent has no seeds, you must give them some.",
                "A move that would capture all their seeds captures nothing.",
                "Capture 25 or more seeds to win. 24 each is a draw.",
                "If nobody can move or capture for long, each keeps the seeds on their side."
        };
        float size = Math.min(h * 0.044f, w * 0.023f);
        for (int i = 0; i < lines.length; i++) text(c, lines[i], w / 2, h * (0.2f + 0.062f * i), size, CREAM, false);
        button(c, "Back", w / 2, h * 0.9f, w * 0.2f, h * 0.11f, true, new Runnable() {
            public void run() { screen = MENU; }
        });
    }

    private String name(int player) {
        if (level == TWO_PLAYERS) return "Player " + (player + 1);
        return player == 0 ? "You" : "Computer";
    }

    private String status() {
        if (game.over) {
            int win = game.winner();
            if (win < 0) return "It's a draw";
            if (level != TWO_PLAYERS) return win == 0 ? "You win!" : "Computer wins";
            return name(win) + " wins!";
        }
        if (notice.length() > 0) return notice;
        if (level == TWO_PLAYERS) return name(game.turn) + "'s turn";
        return game.turn == 0 ? "Your turn" : "Computer is playing...";
    }

    private void layoutBoard(float w, float h) {
        float bw = Math.min(w * 0.95f, h * 0.64f * 3.1f);
        float bh = Math.min(h * 0.64f, bw / 2.1f);
        board.set((w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2);
        float cell = bw / 8f;                       // store + 6 houses + store
        float d = Math.min(cell * 0.92f, bh * 0.44f);
        for (int i = 0; i < 6; i++) {
            float x = board.left + cell * (1.5f + i);
            float low = board.top + bh * 0.73f, high = board.top + bh * 0.27f;
            pit[i].set(x - d / 2, low - d / 2, x + d / 2, low + d / 2);
            // top row runs right to left so sowing goes anticlockwise
            pit[11 - i].set(x - d / 2, high - d / 2, x + d / 2, high + d / 2);
        }
        float sw = cell * 0.84f, sh = bh * 0.8f, cy = board.centerY();
        float lx = board.left + cell * 0.52f, rx = board.right - cell * 0.52f;
        storeRect[0].set(rx - sw / 2, cy - sh / 2, rx + sw / 2, cy + sh / 2);
        storeRect[1].set(lx - sw / 2, cy - sh / 2, lx + sw / 2, cy + sh / 2);
    }

    private void drawBoard(Canvas c) {
        float r = board.height() * 0.42f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66000000);
        RectF shadow = new RectF(board);
        shadow.offset(0, board.height() * 0.05f);
        c.drawRoundRect(shadow, r, r, paint);
        paint.setColor(Color.BLACK);
        paint.setShader(new LinearGradient(0, board.top, 0, board.bottom,
                new int[]{0xFF4A3426, 0xFF24160E, 0xFF38251A}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(board, r, r, paint);
        paint.setShader(null);
        // wood grain
        Random random = new Random(7);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, board.height() * 0.004f));
        for (int i = 0; i < 26; i++) {
            float y = board.top + board.height() * (0.06f + 0.88f * random.nextFloat());
            float x = board.left + board.width() * (0.08f + 0.6f * random.nextFloat());
            float len = board.width() * (0.08f + 0.22f * random.nextFloat());
            paint.setColor(i % 2 == 0 ? 0x22FFC58A : 0x33000000);
            c.drawLine(x, y, x + len, y + board.height() * 0.015f * (random.nextFloat() - 0.5f), paint);
        }
        paint.setColor(0x55000000);
        paint.setStrokeWidth(board.height() * 0.012f);
        c.drawLine(pit[0].left, board.centerY(), pit[5].right, board.centerY(), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void hollow(Canvas c, RectF area, float corner) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        paint.setShader(new RadialGradient(area.centerX(), area.centerY() + area.height() * 0.12f,
                Math.max(area.width(), area.height()) * 0.62f,
                new int[]{0xFFB06A45, 0xFF874A2E, 0xFF3B1D10}, new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(area, corner, corner, paint);
        paint.setShader(null);
    }

    private void ring(Canvas c, RectF area, float corner, int color, float width) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        c.drawRoundRect(area, corner, corner, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void seed(Canvas c, float x, float y, float radius, int variant) {
        int[][] tones = {{0xFFE4E2B0, 0xFF8F8C45}, {0xFFEDEBDD, 0xFF8E8B76}, {0xFFD9D79A, 0xFF76752F}};
        int[] tone = tones[variant % 3];
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66000000);
        c.drawCircle(x + radius * 0.18f, y + radius * 0.3f, radius, paint);
        paint.setColor(Color.BLACK);
        paint.setShader(new RadialGradient(x - radius * 0.35f, y - radius * 0.4f, radius * 1.5f,
                tone[0], tone[1], Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, paint);
        paint.setShader(null);
    }

    /** Spiral layout so each new seed lands in a fresh spot. */
    private void seeds(Canvas c, RectF area, int count, int salt) {
        float radius = Math.min(area.width(), area.height()) * 0.12f;
        float spread = 0.5f - 0.17f;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.39996 + salt;
            double dist = Math.sqrt((i + 0.4) / Math.max(count, 7));
            seed(c, area.centerX() + (float) (Math.cos(angle) * dist) * area.width() * spread,
                    area.centerY() + (float) (Math.sin(angle) * dist) * area.height() * spread,
                    radius, i + salt);
        }
    }

    private void badge(Canvas c, float x, float y, float r, int value) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xEE140B06);
        c.drawCircle(x, y, r, paint);
        text(c, String.valueOf(value), x, y, r * 1.25f, CREAM, true);
    }

    private void drawGame(Canvas c, float w, float h) {
        layoutBoard(w, h);
        drawBoard(c);
        float edge = board.height() * 0.012f;
        for (int i = 0; i < 12; i++) {
            float corner = pit[i].width() / 2;
            hollow(c, pit[i], corner);
            if (i == highlight) ring(c, pit[i], corner, GOLD, edge * 2);
            else if (!busy && !game.over && game.isLegal(i)) ring(c, pit[i], corner, 0xAAF2C14E, edge);
            else if (i == lastMove) ring(c, pit[i], corner, 0x88FFFFFF, edge);
            seeds(c, pit[i], shownPits[i], i);
            badge(c, pit[i].right - pit[i].width() * 0.1f, pit[i].bottom - pit[i].width() * 0.1f,
                    pit[i].width() * 0.15f, shownPits[i]);
        }
        for (int p = 0; p < 2; p++) {
            RectF s = storeRect[p];
            hollow(c, s, s.width() / 2);
            seeds(c, s, shownStore[p], p + 3);
            badge(c, s.centerX(), s.bottom - s.width() * 0.18f, s.width() * 0.19f, shownStore[p]);
        }

        float topY = board.top / 2, bottomY = (board.bottom + h) / 2;
        float size = h * 0.052f;
        String top = name(1) + "  •  " + shownStore[1] + " captured";
        // In a two-player game the far player reads their label the right way up.
        c.save();
        if (level == TWO_PLAYERS) c.rotate(180, w / 2, topY);
        text(c, top, w / 2, topY, size, game.turn == 1 && !game.over ? GOLD : MUTED, true);
        c.restore();
        text(c, name(0) + "  •  " + shownStore[0] + " captured", w * 0.22f, bottomY, size,
                game.turn == 0 && !game.over ? GOLD : MUTED, true);
        text(c, status(), w * 0.66f, bottomY, size, CREAM, false);

        float bw = w * 0.13f, bh = Math.min(h * 0.11f, board.top * 0.8f);
        button(c, "Menu", w * 0.1f, topY, bw, bh, false, new Runnable() {
            public void run() { openMenu(); }
        });
        button(c, "Undo", w * 0.9f, topY, bw, bh, false, new Runnable() {
            public void run() { undo(); }
        });

        if (game.over && !busy) {
            RectF card = new RectF(w * 0.27f, h * 0.24f, w * 0.73f, h * 0.76f);
            paint.setShader(null);
            paint.setColor(0xF2201209);
            c.drawRoundRect(card, h * 0.05f, h * 0.05f, paint);
            ring(c, card, h * 0.05f, GOLD, h * 0.006f);
            text(c, status(), w / 2, h * 0.36f, h * 0.09f, GOLD, true);
            text(c, game.store[0] + "  -  " + game.store[1], w / 2, h * 0.49f, h * 0.08f, CREAM, true);
            button(c, "Play again", w * 0.39f, h * 0.65f, w * 0.18f, h * 0.12f, true, new Runnable() {
                public void run() { start(new Engine(), level); }
            });
            button(c, "Menu", w * 0.61f, h * 0.65f, w * 0.18f, h * 0.12f, false, new Runnable() {
                public void run() { openMenu(); }
            });
        }
    }
}
