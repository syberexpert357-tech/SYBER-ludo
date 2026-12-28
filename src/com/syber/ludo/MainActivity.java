package com.syber.ludo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * SYBER Ludo v2 - Ludo King-style feature set with original art/branding.
 * Modes: VS Computer, Local Multiplayer (pass-and-play with optional AI
 * seats), Online Multiplayer (quick join) and Private Room (code).
 * All drawing is done on a Canvas; rules live in LudoEngine (offline /
 * local) and on the authoritative Python server (online).
 */
public class MainActivity extends Activity {

    private static final int SCREEN_MENU = 0;
    private static final int SCREEN_LOBBY = 1;
    private static final int SCREEN_GAME = 2;
    private static final int SCREEN_SETUP = 3;
    private static final int SCREEN_SETTINGS = 4;
    private static final int SCREEN_HOWTO = 5;

    private static final int MODE_COMPUTER = 0;
    private static final int MODE_LOCAL = 1;
    private static final int MODE_ONLINE = 2;

    private static final String PREFS = "syber_ludo";
    private static final String DEFAULT_SERVER = "https://your-ludo-server.example.com";
    private static final long TURN_LIMIT_MS = 15000;

    private static final int[] PLAYER_COLORS = {
            Color.rgb(229, 57, 53),    // Red
            Color.rgb(67, 160, 71),    // Green
            Color.rgb(251, 192, 45),   // Yellow
            Color.rgb(30, 136, 229)    // Blue
    };
    private static final int[] PLAYER_DARK = {
            Color.rgb(183, 28, 28),
            Color.rgb(27, 94, 32),
            Color.rgb(245, 127, 23),
            Color.rgb(13, 71, 161)
    };

    // Themes: Classic, Royal Night, Candy.
    private static final String[] THEME_NAMES = {"Classic", "Royal Night", "Candy"};
    private static final int[][] THEME_BG = {
            {Color.rgb(24, 22, 72), Color.rgb(74, 30, 110)},
            {Color.rgb(6, 8, 24), Color.rgb(26, 22, 54)},
            {Color.rgb(255, 138, 196), Color.rgb(150, 80, 220)}
    };
    private static final int[] THEME_BOARD = {
            Color.rgb(252, 250, 244), Color.rgb(32, 34, 58), Color.rgb(255, 244, 250)};
    private static final int[] THEME_CELL = {
            Color.WHITE, Color.rgb(52, 56, 88), Color.WHITE};
    private static final int[] THEME_CELL_BORDER = {
            Color.rgb(150, 150, 165), Color.rgb(96, 102, 140), Color.rgb(230, 170, 205)};
    private static final int[] THEME_INNER = {
            Color.WHITE, Color.rgb(24, 26, 46), Color.WHITE};
    private static final int[] THEME_TEXT = {
            Color.WHITE, Color.rgb(255, 224, 130), Color.WHITE};
    private static final int[] THEME_SUBTEXT = {
            Color.rgb(205, 205, 238), Color.rgb(190, 190, 220), Color.rgb(255, 240, 250)};
    private static final int[] THEME_PANEL = {
            Color.argb(235, 255, 255, 255), Color.argb(240, 30, 32, 58),
            Color.argb(240, 255, 255, 255)};
    private static final int[] THEME_PANEL_TEXT = {
            Color.rgb(35, 35, 60), Color.rgb(240, 235, 215), Color.rgb(90, 30, 80)};

    private static final String[] QUICK_MESSAGES = {
            "Good luck!", "Nice move!", "Hurry up!", "Oops!", "Well played!"};
    private static final String[] EMOJIS = {
            "\uD83D\uDE00", "\uD83D\uDE0E", "\uD83D\uDE1C",
            "\uD83D\uDD25", "\uD83D\uDC4F", "\uD83D\uDE22"};

    private GameView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private ToneGenerator tones;
    private Vibrator vibrator;
    private boolean activityResumed = false;

    private int screen = SCREEN_MENU;
    private int settingsReturnScreen = SCREEN_MENU;
    private int gameMode = MODE_COMPUTER;
    private String message = "";

    // Profile / wallet / settings (persisted)
    private String playerName = "SYBER";
    private String serverUrl = DEFAULT_SERVER;
    private int coins = 1000;
    private int gems = 10;
    private int wins = 0;
    private int themeIndex = 0;
    private boolean soundOn = true;
    private boolean musicOn = true;
    private boolean vibrationOn = true;

    // Setup screen state
    private int setupMode = MODE_COMPUTER;
    private int setupCount = 4;
    private int setupHumanSeat = 0;
    private final boolean[] localSeatAi = {false, false, false, false};
    private final String[] localNames = {"", "Player Green",
            "Player Yellow", "Player Blue"};

    // Current local/computer game seats
    private final LudoEngine engine = new LudoEngine();
    private final boolean[] seatActive = {true, true, true, true};
    private final boolean[] seatAi = {false, true, true, true};
    private final String[] seatNames = {"You", "Computer Green",
            "Computer Yellow", "Computer Blue"};
    private final boolean[] seatAiAtStart = {false, true, true, true};
    private final String[] seatNamesAtStart = {"You", "Computer Green",
            "Computer Yellow", "Computer Blue"};
    private int profileSeat = 0;

    // Online state
    private String roomCode = "";
    private String playerId = "";
    private int yourSeat = -1;
    private int hostSeat = 0;
    private boolean roomPrivate = false;
    private boolean onlineStarted = false;
    private final int[][] onlineTokens = new int[4][4];
    private final String[] onlineNames = {"Red", "Green", "Yellow", "Blue"};
    private final String[] onlineTypes = {"empty", "empty", "empty", "empty"};
    private final boolean[] onlineResigned = new boolean[4];
    private int onlineTurn = 0;
    private int onlineDice = 0;
    private String onlinePhase = "lobby";
    private final boolean[] onlineMovable = new boolean[4];
    private int onlineWinner = -1;
    private int onlineVersion = -1;
    private final List<String> onlineChatHistory = new ArrayList<>();
    private int lastChatId = 0;
    private volatile boolean polling = false;
    private boolean requestInFlight = false;
    private int sessionGeneration = 0;

    // Animation / effects state
    private boolean animatingToken = false;
    private int animPlayer = -1;
    private int animToken = -1;
    private final List<float[]> animPath = new ArrayList<>();
    private long animStartMs = 0;
    private static final long ANIM_STEP_MS = 210;
    private long diceRollingUntil = 0;
    private int displayDice = 6;
    private long shakeUntil = 0;
    private final List<Particle> particles = new ArrayList<>();
    private long lastParticleMs = 0;

    // Pause / chat / bubbles / timer / rewards
    private boolean paused = false;
    private boolean chatOpen = false;
    private final List<String> localChatHistory = new ArrayList<>();
    private final String[] bubbleText = {"", "", "", ""};
    private final long[] bubbleUntil = new long[4];
    private long turnDeadlineMs = 0;
    private boolean rewardClaimed = true;
    private int rewardAmount = 0;
    private int lastHumanTurnSeat = -1;

    private static class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float size;
        int color;
        long bornMs;
        long lifeMs;
        boolean confetti;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadPrefs();
        for (int p = 0; p < 4; p++) {
            for (int t = 0; t < 4; t++) onlineTokens[p][t] = LudoEngine.BASE;
        }
        try {
            tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 60);
        } catch (RuntimeException ignored) {
            tones = null;
        }
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        view = new GameView(this);
        setContentView(view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        handler.removeCallbacks(timerRunnable);
        handler.postDelayed(timerRunnable, 250);
        updateMusic();
        if (gameMode == MODE_ONLINE && !roomCode.isEmpty()
                && (screen == SCREEN_LOBBY || screen == SCREEN_GAME)) {
            startPolling();
        }
        if (view != null) view.invalidate();
    }

    @Override
    protected void onPause() {
        activityResumed = false;
        polling = false;
        handler.removeCallbacks(timerRunnable);
        stopMusic();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        polling = false;
        handler.removeCallbacksAndMessages(null);
        if (tones != null) tones.release();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (chatOpen) {
            chatOpen = false;
            view.invalidate();
        } else if (screen == SCREEN_GAME) {
            paused = !paused;
            view.invalidate();
        } else if (screen == SCREEN_SETTINGS) {
            screen = settingsReturnScreen;
            view.invalidate();
        } else if (screen != SCREEN_MENU) {
            goToMenu();
        } else {
            super.onBackPressed();
        }
    }

    private void goToMenu() {
        polling = false;
        sessionGeneration++;
        requestInFlight = false;
        handler.removeCallbacksAndMessages(null);
        animatingToken = false;
        paused = false;
        chatOpen = false;
        particles.clear();
        screen = SCREEN_MENU;
        handler.postDelayed(timerRunnable, 250);
        updateMusic();
        view.invalidate();
    }

    // ------------------------------------------------------------ prefs

    private void loadPrefs() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        playerName = prefs.getString("playerName", "SYBER");
        serverUrl = prefs.getString("serverUrl", DEFAULT_SERVER);
        coins = prefs.getInt("coins", 1000);
        gems = prefs.getInt("gems", 10);
        wins = prefs.getInt("wins", 0);
        themeIndex = Math.max(0, Math.min(2, prefs.getInt("theme", 0)));
        soundOn = prefs.getBoolean("sound", true);
        musicOn = prefs.getBoolean("music", true);
        vibrationOn = prefs.getBoolean("vibration", true);
    }

    private void savePrefs() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString("playerName", playerName)
                .putString("serverUrl", serverUrl)
                .putInt("coins", coins)
                .putInt("gems", gems)
                .putInt("wins", wins)
                .putInt("theme", themeIndex)
                .putBoolean("sound", soundOn)
                .putBoolean("music", musicOn)
                .putBoolean("vibration", vibrationOn)
                .apply();
    }

    private int profileLevel() {
        return 1 + wins / 3;
    }

    // ------------------------------------------------- sound / music / buzz

    private void playTone(int tone, int durationMs) {
        if (!soundOn || tones == null) return;
        try {
            tones.startTone(tone, durationMs);
        } catch (RuntimeException ignored) {
        }
    }

    private void clickSound() {
        playTone(ToneGenerator.TONE_PROP_BEEP, 70);
    }

    private boolean musicPlaying = false;
    private int musicStep = 0;
    private final int[] musicNotes = {
            ToneGenerator.TONE_DTMF_1, ToneGenerator.TONE_DTMF_3,
            ToneGenerator.TONE_DTMF_5, ToneGenerator.TONE_DTMF_6,
            ToneGenerator.TONE_DTMF_5, ToneGenerator.TONE_DTMF_3,
            ToneGenerator.TONE_DTMF_2, ToneGenerator.TONE_DTMF_3};
    private final Runnable musicRunnable = new Runnable() {
        @Override
        public void run() {
            if (!musicPlaying) return;
            if (musicOn && soundOn && activityResumed
                    && screen != SCREEN_GAME && tones != null) {
                try {
                    tones.startTone(musicNotes[musicStep % musicNotes.length], 240);
                } catch (RuntimeException ignored) {
                }
                musicStep++;
            }
            handler.postDelayed(this, 720);
        }
    };

    private void updateMusic() {
        boolean shouldPlay = musicOn && activityResumed && screen != SCREEN_GAME;
        if (shouldPlay && !musicPlaying) {
            musicPlaying = true;
            handler.removeCallbacks(musicRunnable);
            handler.postDelayed(musicRunnable, 350);
        } else if (!shouldPlay) {
            stopMusic();
        }
    }

    private void stopMusic() {
        musicPlaying = false;
        handler.removeCallbacks(musicRunnable);
    }

    private void vibrate(long ms) {
        if (!vibrationOn || vibrator == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(
                        ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(ms);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------- turn timer

    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            checkTurnTimer();
            handler.postDelayed(this, 250);
        }
    };

    private void resetTurnTimer() {
        turnDeadlineMs = System.currentTimeMillis() + TURN_LIMIT_MS;
    }

    private float turnTimeFraction() {
        if (turnDeadlineMs <= 0) return 1f;
        float left = (turnDeadlineMs - System.currentTimeMillis())
                / (float) TURN_LIMIT_MS;
        return Math.max(0f, Math.min(1f, left));
    }

    private void checkTurnTimer() {
        if (screen != SCREEN_GAME || paused || chatOpen || !activityResumed) {
            if (turnDeadlineMs > 0) turnDeadlineMs += 250;
            return;
        }
        if (gameMode == MODE_ONLINE || engine.winner != -1) return;
        int seat = engine.turn;
        if (!seatActive[seat] || seatAi[seat]) return;
        if (engine.phase != LudoEngine.PHASE_ROLL
                && engine.phase != LudoEngine.PHASE_MOVE) return;
        long now = System.currentTimeMillis();
        if (animatingToken || now < diceRollingUntil) {
            turnDeadlineMs += 250;
            return;
        }
        if (turnDeadlineMs > 0 && now >= turnDeadlineMs) {
            // Keep the game moving: auto-roll / auto-move for idle humans.
            resetTurnTimer();
            toast(seatNames[seat] + " took too long - auto move");
            if (engine.phase == LudoEngine.PHASE_ROLL) {
                humanRollLocal();
            } else {
                int token = engine.chooseAiMove(seat, engine.dice);
                if (token >= 0) animateLocalMove(token);
            }
        }
    }

    /** Posts a game-flow action that waits while paused/backgrounded. */
    private void postGameDelayed(final Runnable action, long delayMs) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (paused || !activityResumed) {
                    handler.postDelayed(this, 500);
                    return;
                }
                if (screen != SCREEN_GAME) return;
                action.run();
            }
        }, delayMs);
    }

    // --------------------------------------------------------- setup flow

    private boolean[] setupActiveSeats() {
        boolean[] active = new boolean[4];
        if (setupMode == MODE_COMPUTER) {
            if (setupCount == 2) {
                active[setupHumanSeat] = true;
                active[(setupHumanSeat + 2) % 4] = true;
            } else {
                for (int i = 0; i < setupCount; i++) {
                    active[(setupHumanSeat + i) % 4] = true;
                }
            }
        } else {
            if (setupCount == 2) {
                active[0] = true;
                active[2] = true;
            } else {
                for (int i = 0; i < setupCount; i++) active[i] = true;
            }
        }
        return active;
    }

    private void openSetup(int mode) {
        setupMode = mode;
        screen = SCREEN_SETUP;
        updateMusic();
        view.invalidate();
    }

    private void startSetupGame() {
        boolean[] active = setupActiveSeats();
        for (int seat = 0; seat < 4; seat++) {
            seatActive[seat] = active[seat];
            if (setupMode == MODE_COMPUTER) {
                seatAi[seat] = seat != setupHumanSeat;
                seatNames[seat] = seat == setupHumanSeat
                        ? playerName
                        : "Computer " + LudoEngine.PLAYER_NAMES[seat];
            } else {
                seatAi[seat] = localSeatAi[seat];
                if (seatAi[seat]) {
                    seatNames[seat] = "Computer " + LudoEngine.PLAYER_NAMES[seat];
                } else if (seat == 0) {
                    seatNames[seat] = playerName;
                } else {
                    seatNames[seat] = localNames[seat];
                }
            }
            seatAiAtStart[seat] = seatAi[seat];
            seatNamesAtStart[seat] = seatNames[seat];
        }
        profileSeat = setupMode == MODE_COMPUTER ? setupHumanSeat : firstHumanSeat();
        gameMode = setupMode;
        beginLocalGame();
    }

    private int firstHumanSeat() {
        for (int seat = 0; seat < 4; seat++) {
            if (seatActive[seat] && !seatAi[seat]) return seat;
        }
        return 0;
    }

    private int humanSeatCount() {
        int count = 0;
        for (int seat = 0; seat < 4; seat++) {
            if (seatActive[seat] && !seatAi[seat]) count++;
        }
        return count;
    }

    private void beginLocalGame() {
        polling = false;
        paused = false;
        chatOpen = false;
        particles.clear();
        localChatHistory.clear();
        for (int seat = 0; seat < 4; seat++) bubbleUntil[seat] = 0;
        rewardClaimed = false;
        rewardAmount = 0;
        lastHumanTurnSeat = -1;
        int first = 0;
        while (first < 4 && !seatActive[first]) first++;
        engine.resetGame(seatActive, first % 4);
        message = turnMessage();
        screen = SCREEN_GAME;
        stopMusic();
        resetTurnTimer();
        view.invalidate();
        maybeScheduleAi();
    }

    private void restartLocalGame() {
        for (int seat = 0; seat < 4; seat++) {
            seatAi[seat] = seatAiAtStart[seat];
            seatNames[seat] = seatNamesAtStart[seat];
        }
        beginLocalGame();
    }

    // ---------------------------------------------------- local game flow

    private boolean isHumanLocalTurn() {
        return gameMode != MODE_ONLINE && engine.winner == -1
                && seatActive[engine.turn] && !seatAi[engine.turn];
    }

    private String turnMessage() {
        if (engine.winner != -1) return seatNames[engine.winner] + " wins!";
        if (seatAi[engine.turn]) {
            return seatNames[engine.turn] + " is thinking...";
        }
        return seatNames[engine.turn] + " - tap the dice";
    }

    private void humanRollLocal() {
        if (!isHumanLocalTurn() || engine.phase != LudoEngine.PHASE_ROLL
                || animatingToken || paused) {
            return;
        }
        int value = engine.rollDice();
        animateDice(value, new Runnable() {
            @Override
            public void run() {
                afterLocalRoll();
            }
        });
    }

    private void afterLocalRoll() {
        message = engine.lastMessage;
        resetTurnTimer();
        view.invalidate();
        if (engine.phase == LudoEngine.PHASE_PASS) {
            postGameDelayed(new Runnable() {
                @Override
                public void run() {
                    engine.passTurn();
                    message = turnMessage();
                    resetTurnTimer();
                    view.invalidate();
                    maybeScheduleAi();
                }
            }, 1000);
        } else if (engine.phase == LudoEngine.PHASE_MOVE
                && seatAi[engine.turn]) {
            postGameDelayed(new Runnable() {
                @Override
                public void run() {
                    aiMoveLocal();
                }
            }, 550);
        }
    }

    private void maybeScheduleAi() {
        if (gameMode == MODE_ONLINE || screen != SCREEN_GAME) return;
        if (engine.winner != -1 || !seatAi[engine.turn]) return;
        if (engine.phase != LudoEngine.PHASE_ROLL) return;
        postGameDelayed(new Runnable() {
            @Override
            public void run() {
                if (gameMode == MODE_ONLINE || engine.winner != -1) return;
                if (!seatAi[engine.turn]
                        || engine.phase != LudoEngine.PHASE_ROLL) return;
                int value = engine.rollDice();
                animateDice(value, new Runnable() {
                    @Override
                    public void run() {
                        afterLocalRoll();
                    }
                });
            }
        }, 850);
    }

    private void aiMoveLocal() {
        if (gameMode == MODE_ONLINE || engine.winner != -1) return;
        if (engine.phase != LudoEngine.PHASE_MOVE || !seatAi[engine.turn]) return;
        int token = engine.chooseAiMove(engine.turn, engine.dice);
        if (token < 0) {
            engine.phase = LudoEngine.PHASE_PASS;
            afterLocalRoll();
            return;
        }
        animateLocalMove(token);
    }

    private void animateLocalMove(final int token) {
        if (engine.phase != LudoEngine.PHASE_MOVE || animatingToken) return;
        if (!LudoEngine.canMoveToken(engine.tokens, engine.turn, token,
                engine.dice)) return;
        final int player = engine.turn;
        int from = engine.tokens[player][token];
        int to = (from == LudoEngine.BASE) ? 0 : from + engine.dice;
        startTokenAnimation(player, token, from, to, new Runnable() {
            @Override
            public void run() {
                LudoEngine.MoveResult result = engine.applyMove(token);
                if (result != null) {
                    onMoveEffects(player, token, result.capturedCount,
                            result.finishedToken, result.won);
                    message = result.won ? turnMessage()
                            : (isHumanLocalTurn()
                                    && engine.phase == LudoEngine.PHASE_ROLL
                                    ? turnMessage() : engine.lastMessage);
                }
                resetTurnTimer();
                view.invalidate();
                checkWinnerRewards();
                maybeScheduleAi();
            }
        });
    }

    private void onMoveEffects(int player, int token, int captured,
                               boolean finishedToken, boolean won) {
        if (captured > 0) {
            playTone(ToneGenerator.TONE_PROP_NACK, 220);
            shakeUntil = System.currentTimeMillis() + 280;
            spawnCaptureParticles(player, token);
            if (gameMode == MODE_ONLINE
                    ? player != yourSeat : seatAi[player]) {
                vibrate(70);
            }
            if (gameMode != MODE_ONLINE && seatAi[player]
                    && random.nextInt(100) < 55) {
                showBubble(player, random.nextBoolean() ? "Oops!" : "\uD83D\uDD25");
            }
        } else if (finishedToken) {
            playTone(ToneGenerator.TONE_PROP_ACK, 220);
        } else {
            playTone(ToneGenerator.TONE_PROP_BEEP, 90);
        }
        if (won) {
            playTone(ToneGenerator.TONE_PROP_ACK, 450);
        }
    }

    private void resignLocal() {
        int seat = isHumanLocalTurn() ? engine.turn : profileSeat;
        if (seat < 0 || seatAi[seat] || engine.winner != -1) {
            toast("No human seat to resign");
            return;
        }
        paused = false;
        seatAi[seat] = true;
        toast(seatNames[seat] + " resigned - computer takes over");
        addLocalChat(seat, "I resign. Good game!");
        if (humanSeatCount() == 0) {
            int leader = -1;
            int bestScore = -1;
            for (int s = 0; s < 4; s++) {
                if (!seatActive[s] || s == seat) continue;
                int score = engine.finishedCount(s) * 1000;
                for (int t = 0; t < 4; t++) {
                    score += Math.max(engine.tokens[s][t], 0);
                }
                if (score > bestScore) {
                    bestScore = score;
                    leader = s;
                }
            }
            engine.winner = leader;
            engine.phase = LudoEngine.PHASE_FINISHED;
            message = turnMessage();
            checkWinnerRewards();
        } else if (engine.turn == seat
                && engine.phase == LudoEngine.PHASE_MOVE) {
            postGameDelayed(new Runnable() {
                @Override
                public void run() {
                    aiMoveLocal();
                }
            }, 500);
        } else {
            maybeScheduleAi();
        }
        view.invalidate();
    }

    // ------------------------------------------------------------ rewards

    private int currentWinner() {
        return gameMode == MODE_ONLINE ? onlineWinner : engine.winner;
    }

    private boolean canHumanRoll() {
        if (animatingToken || paused || currentWinner() != -1) return false;
        if (gameMode == MODE_ONLINE) {
            return onlineStarted && onlineTurn == yourSeat
                    && "roll".equals(onlinePhase)
                    && yourSeat >= 0
                    && "human".equals(onlineTypes[yourSeat]);
        }
        return isHumanLocalTurn() && engine.phase == LudoEngine.PHASE_ROLL;
    }

    private void checkWinnerRewards() {
        int winner = currentWinner();
        if (winner == -1 || rewardClaimed) return;
        rewardClaimed = true;
        spawnConfetti();
        boolean profileWon = gameMode == MODE_ONLINE
                ? winner == yourSeat : winner == profileSeat;
        if (profileWon) {
            rewardAmount = gameMode == MODE_ONLINE ? 500 : 200;
            coins += rewardAmount;
            wins++;
            savePrefs();
        } else {
            rewardAmount = 0;
        }
        view.invalidate();
    }

    // ----------------------------------------------------------- particles

    private void spawnCaptureParticles(int player, int token) {
        float cx = view.tokenCenters[player][token][0];
        float cy = view.tokenCenters[player][token][1];
        if (cx == 0 && cy == 0) return;
        long now = System.currentTimeMillis();
        for (int i = 0; i < 26; i++) {
            Particle p = new Particle();
            double angle = random.nextDouble() * Math.PI * 2;
            float speed = view.dp(60 + random.nextInt(150));
            p.x = cx;
            p.y = cy;
            p.vx = (float) Math.cos(angle) * speed;
            p.vy = (float) Math.sin(angle) * speed - view.dp(50);
            p.size = view.dp(2.5f + random.nextFloat() * 3.5f);
            p.color = i % 3 == 0 ? Color.rgb(255, 193, 7) : PLAYER_COLORS[player];
            p.bornMs = now;
            p.lifeMs = 550 + random.nextInt(450);
            p.confetti = false;
            particles.add(p);
        }
    }

    private void spawnConfetti() {
        if (view.getWidth() == 0) return;
        long now = System.currentTimeMillis();
        int[] colors = {PLAYER_COLORS[0], PLAYER_COLORS[1], PLAYER_COLORS[2],
                PLAYER_COLORS[3], Color.rgb(255, 193, 7), Color.WHITE};
        for (int i = 0; i < 130; i++) {
            Particle p = new Particle();
            p.x = random.nextFloat() * view.getWidth();
            p.y = -view.dp(random.nextInt(220));
            p.vx = view.dp(random.nextInt(61) - 30);
            p.vy = view.dp(90 + random.nextInt(150));
            p.size = view.dp(3.5f + random.nextFloat() * 4.5f);
            p.color = colors[random.nextInt(colors.length)];
            p.bornMs = now;
            p.lifeMs = 2600 + random.nextInt(1600);
            p.confetti = true;
            particles.add(p);
        }
    }

    private void updateParticles() {
        long now = System.currentTimeMillis();
        if (lastParticleMs == 0) lastParticleMs = now;
        float dt = Math.min(0.05f, (now - lastParticleMs) / 1000f);
        lastParticleMs = now;
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            if (now - p.bornMs > p.lifeMs) {
                particles.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += (p.confetti ? view.dp(55) : view.dp(340)) * dt;
            if (p.confetti) {
                p.x += (float) Math.sin((now + i * 37) / 240.0) * view.dp(0.7f);
            }
        }
    }

    // --------------------------------------------------------------- chat

    private void showBubble(int seat, String text) {
        if (seat < 0 || seat > 3) return;
        bubbleText[seat] = text;
        bubbleUntil[seat] = System.currentTimeMillis() + 3000;
        view.invalidate();
    }

    private void addLocalChat(int seat, String text) {
        localChatHistory.add(seatNames[seat] + ": " + text);
        while (localChatHistory.size() > 20) localChatHistory.remove(0);
        showBubble(seat, text);
    }

    private void sendChat(String text) {
        chatOpen = false;
        clickSound();
        if (gameMode == MODE_ONLINE) {
            sendOnlineChat(text);
            view.invalidate();
            return;
        }
        int seat = isHumanLocalTurn() ? engine.turn : profileSeat;
        addLocalChat(seat, text);
        // AI occasionally replies.
        if (random.nextInt(100) < 50) {
            final List<Integer> aiSeats = new ArrayList<>();
            for (int s = 0; s < 4; s++) {
                if (seatActive[s] && seatAi[s]) aiSeats.add(s);
            }
            if (!aiSeats.isEmpty()) {
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (screen != SCREEN_GAME || gameMode == MODE_ONLINE) return;
                        int aiSeat = aiSeats.get(random.nextInt(aiSeats.size()));
                        String reply = random.nextBoolean()
                                ? QUICK_MESSAGES[random.nextInt(QUICK_MESSAGES.length)]
                                : EMOJIS[random.nextInt(EMOJIS.length)];
                        addLocalChat(aiSeat, reply);
                    }
                }, 900 + random.nextInt(700));
            }
        }
        view.invalidate();
    }

    // ------------------------------------------------------------- online

    private interface JsonCallback {
        void onOk(JSONObject json);
        void onError(String error);
    }

    private String normalizedServerUrl() {
        String url = serverUrl.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        return url;
    }

    private void httpJson(final String method, final String path,
                          final JSONObject body, final JsonCallback callback) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection connection = null;
                try {
                    URL url = new URL(normalizedServerUrl() + path);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod(method);
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(8000);
                    connection.setRequestProperty("Content-Type", "application/json");
                    if (body != null) {
                        connection.setDoOutput(true);
                        OutputStream out = connection.getOutputStream();
                        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                        out.close();
                    }
                    int status = connection.getResponseCode();
                    InputStream stream = status >= 400
                            ? connection.getErrorStream()
                            : connection.getInputStream();
                    String text = readAll(stream);
                    final JSONObject json = text.isEmpty()
                            ? new JSONObject() : new JSONObject(text);
                    if (status >= 400) {
                        final String error = json.optString("error",
                                "Server error " + status);
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(error);
                            }
                        });
                    } else {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                callback.onOk(json);
                            }
                        });
                    }
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onError("Cannot reach server. Check the "
                                    + "server URL in Settings and your internet.");
                        }
                    });
                } finally {
                    if (connection != null) connection.disconnect();
                }
            }
        }).start();
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8));
        StringBuilder builder = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) builder.append(line);
        reader.close();
        return builder.toString();
    }

    /** Shared success handler for create / quick-join / join-by-code. */
    private void enterRoom(JSONObject json, String fallbackCode) {
        roomCode = json.optString("code", fallbackCode);
        playerId = json.optString("playerId");
        yourSeat = json.optInt("seat", -1);
        gameMode = MODE_ONLINE;
        onlineVersion = -1;
        lastChatId = 0;
        onlineChatHistory.clear();
        rewardClaimed = false;
        rewardAmount = 0;
        paused = false;
        chatOpen = false;
        applyOnlineState(json.optJSONObject("state"));
        screen = SCREEN_LOBBY;
        message = roomPrivate
                ? "Private room - share the code with friends"
                : "Share the room code, or wait for players";
        stopMusic();
        startPolling();
        view.invalidate();
    }

    private void createRoom(boolean privateRoom) {
        if (requestInFlight) return;
        requestInFlight = true;
        final int generation = sessionGeneration;
        message = "Creating room...";
        view.invalidate();
        try {
            JSONObject body = new JSONObject();
            body.put("name", playerName);
            body.put("private", privateRoom);
            httpJson("POST", "/rooms", body, new JsonCallback() {
                @Override
                public void onOk(JSONObject json) {
                    requestInFlight = false;
                    if (generation != sessionGeneration) return;
                    enterRoom(json, "");
                }

                @Override
                public void onError(String error) {
                    requestInFlight = false;
                    toast(error);
                    view.invalidate();
                }
            });
        } catch (Exception e) {
            requestInFlight = false;
            toast("Could not create room");
        }
    }

    private void quickJoin() {
        if (requestInFlight) return;
        requestInFlight = true;
        final int generation = sessionGeneration;
        message = "Finding a game...";
        view.invalidate();
        try {
            JSONObject body = new JSONObject();
            body.put("name", playerName);
            httpJson("POST", "/rooms/quick", body, new JsonCallback() {
                @Override
                public void onOk(JSONObject json) {
                    requestInFlight = false;
                    if (generation != sessionGeneration) return;
                    enterRoom(json, "");
                }

                @Override
                public void onError(String error) {
                    requestInFlight = false;
                    toast(error);
                    view.invalidate();
                }
            });
        } catch (Exception e) {
            requestInFlight = false;
            toast("Could not find a game");
        }
    }

    private void joinRoom(final String code) {
        if (requestInFlight) return;
        requestInFlight = true;
        final int generation = sessionGeneration;
        message = "Joining room...";
        view.invalidate();
        try {
            JSONObject body = new JSONObject();
            body.put("name", playerName);
            httpJson("POST", "/rooms/" + code + "/join", body, new JsonCallback() {
                @Override
                public void onOk(JSONObject json) {
                    requestInFlight = false;
                    if (generation != sessionGeneration) return;
                    enterRoom(json, code);
                }

                @Override
                public void onError(String error) {
                    requestInFlight = false;
                    toast(error);
                    view.invalidate();
                }
            });
        } catch (Exception e) {
            requestInFlight = false;
            toast("Could not join room");
        }
    }

    private void onlineAction(String action, JSONObject extra,
                              final boolean goMenuOnOk) {
        if (requestInFlight) return;
        requestInFlight = true;
        try {
            JSONObject body = extra == null ? new JSONObject() : extra;
            body.put("playerId", playerId);
            httpJson("POST", "/rooms/" + roomCode + "/" + action, body,
                    new JsonCallback() {
                        @Override
                        public void onOk(JSONObject json) {
                            requestInFlight = false;
                            if (goMenuOnOk) {
                                goToMenu();
                                return;
                            }
                            applyOnlineState(json.optJSONObject("state"));
                            view.invalidate();
                        }

                        @Override
                        public void onError(String error) {
                            requestInFlight = false;
                            toast(error);
                            view.invalidate();
                        }
                    });
        } catch (Exception e) {
            requestInFlight = false;
        }
    }

    private void startOnlineGame() {
        rewardClaimed = false;
        rewardAmount = 0;
        onlineAction("start", null, false);
    }

    private void rematchOnline() {
        rewardClaimed = false;
        rewardAmount = 0;
        particles.clear();
        onlineAction("rematch", null, false);
    }

    private void resignOnline() {
        paused = false;
        toast("You resigned - computer takes over your seat");
        onlineAction("resign", null, true);
    }

    private void sendOnlineChat(String text) {
        try {
            JSONObject body = new JSONObject();
            body.put("text", text);
            // Chat must not block roll/move requests, so it bypasses
            // requestInFlight and simply refreshes state on success.
            body.put("playerId", playerId);
            httpJson("POST", "/rooms/" + roomCode + "/chat", body,
                    new JsonCallback() {
                        @Override
                        public void onOk(JSONObject json) {
                            applyOnlineState(json.optJSONObject("state"));
                            view.invalidate();
                        }

                        @Override
                        public void onError(String error) {
                            toast(error);
                        }
                    });
        } catch (Exception ignored) {
        }
    }

    private void onlineRoll() {
        if (requestInFlight || animatingToken || paused) return;
        if (!canHumanRoll()) return;
        requestInFlight = true;
        try {
            JSONObject body = new JSONObject();
            body.put("playerId", playerId);
            httpJson("POST", "/rooms/" + roomCode + "/roll", body,
                    new JsonCallback() {
                        @Override
                        public void onOk(JSONObject json) {
                            requestInFlight = false;
                            int value = json.optInt("dice", 0);
                            if (value >= 1 && value <= 6) {
                                animateDice(value, null);
                            }
                            applyOnlineState(json.optJSONObject("state"));
                            view.invalidate();
                        }

                        @Override
                        public void onError(String error) {
                            requestInFlight = false;
                            toast(error);
                        }
                    });
        } catch (Exception e) {
            requestInFlight = false;
        }
    }

    private void onlineMove(int token) {
        if (requestInFlight || animatingToken || paused) return;
        if (onlineTurn != yourSeat || !"move".equals(onlinePhase)) return;
        if (token < 0 || token > 3 || !onlineMovable[token]) return;
        requestInFlight = true;
        try {
            JSONObject body = new JSONObject();
            body.put("playerId", playerId);
            body.put("token", token);
            httpJson("POST", "/rooms/" + roomCode + "/move", body,
                    new JsonCallback() {
                        @Override
                        public void onOk(JSONObject json) {
                            requestInFlight = false;
                            applyOnlineState(json.optJSONObject("state"));
                            view.invalidate();
                        }

                        @Override
                        public void onError(String error) {
                            requestInFlight = false;
                            toast(error);
                        }
                    });
        } catch (Exception e) {
            requestInFlight = false;
        }
    }

    private void startPolling() {
        if (polling) return;
        polling = true;
        final int generation = sessionGeneration;
        new Thread(new Runnable() {
            @Override
            public void run() {
                while (polling && generation == sessionGeneration) {
                    httpJson("GET", "/rooms/" + roomCode + "?playerId=" + playerId,
                            null, new JsonCallback() {
                                @Override
                                public void onOk(JSONObject json) {
                                    if (!polling
                                            || generation != sessionGeneration) return;
                                    applyOnlineState(json);
                                    view.invalidate();
                                }

                                @Override
                                public void onError(String error) {
                                    // Keep polling; transient network errors
                                    // should not kick the player out.
                                }
                            });
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }).start();
    }

    private void applyOnlineState(JSONObject state) {
        if (state == null) return;
        int version = state.optInt("version", -1);
        boolean changed = version != onlineVersion;
        boolean wasStarted = onlineStarted;
        int oldTurn = onlineTurn;
        String oldPhase = onlinePhase;

        int[][] oldTokens = new int[4][4];
        for (int p = 0; p < 4; p++) {
            System.arraycopy(onlineTokens[p], 0, oldTokens[p], 0, 4);
        }

        roomCode = state.optString("code", roomCode);
        roomPrivate = state.optBoolean("private", false);
        onlineStarted = state.optBoolean("started", false);
        hostSeat = state.optInt("hostSeat", 0);
        int seat = state.optInt("yourSeat", -1);
        if (seat >= 0) yourSeat = seat;
        onlineTurn = state.optInt("turn", 0);
        onlineDice = state.optInt("dice", 0);
        onlinePhase = state.optString("phase", "lobby");
        onlineWinner = state.optInt("winner", -1);

        JSONArray players = state.optJSONArray("players");
        if (players != null) {
            for (int i = 0; i < Math.min(4, players.length()); i++) {
                JSONObject player = players.optJSONObject(i);
                if (player == null) continue;
                String name = player.optString("name", "");
                onlineNames[i] = name.isEmpty()
                        ? LudoEngine.PLAYER_NAMES[i] : name;
                onlineTypes[i] = player.optString("type", "empty");
                onlineResigned[i] = player.optBoolean("resigned", false);
            }
        }
        JSONArray tokens = state.optJSONArray("tokens");
        if (tokens != null) {
            for (int p = 0; p < Math.min(4, tokens.length()); p++) {
                JSONArray row = tokens.optJSONArray(p);
                if (row == null) continue;
                for (int t = 0; t < Math.min(4, row.length()); t++) {
                    onlineTokens[p][t] = row.optInt(t, LudoEngine.BASE);
                }
            }
        }
        for (int t = 0; t < 4; t++) onlineMovable[t] = false;
        JSONArray movable = state.optJSONArray("movable");
        if (movable != null) {
            for (int i = 0; i < movable.length(); i++) {
                int token = movable.optInt(i, -1);
                if (token >= 0 && token < 4) onlineMovable[token] = true;
            }
        }
        JSONArray log = state.optJSONArray("log");
        if (log != null && log.length() > 0) {
            message = log.optString(log.length() - 1, message);
        }

        // Chat history + speech bubbles for new messages.
        JSONArray chat = state.optJSONArray("chat");
        if (chat != null) {
            onlineChatHistory.clear();
            for (int i = 0; i < chat.length(); i++) {
                JSONObject entry = chat.optJSONObject(i);
                if (entry == null) continue;
                int id = entry.optInt("id", 0);
                int chatSeat = entry.optInt("seat", -1);
                String text = entry.optString("text", "");
                String name = entry.optString("name", "");
                onlineChatHistory.add(name + ": " + text);
                if (id > lastChatId) {
                    lastChatId = id;
                    if (changed && wasStarted) {
                        showBubble(chatSeat, text);
                    }
                }
            }
        }

        if (onlineWinner != -1) {
            message = onlineNames[onlineWinner] + " wins!";
        } else if (onlineStarted && onlineTurn == yourSeat
                && "roll".equals(onlinePhase)
                && "human".equals(onlineTypes[yourSeat])) {
            message = "Your turn - tap the dice";
            if (oldTurn != onlineTurn) vibrate(35);
        } else if (onlineStarted && onlineTurn == yourSeat
                && "move".equals(onlinePhase)) {
            message = "You rolled " + onlineDice + " - tap a glowing token";
        }

        if (changed && (oldTurn != onlineTurn
                || !oldPhase.equals(onlinePhase))) {
            resetTurnTimer();
        }

        // Screen transitions: lobby -> game on start, game -> lobby on rematch.
        if (onlineStarted && screen == SCREEN_LOBBY) {
            screen = SCREEN_GAME;
            rewardClaimed = false;
            rewardAmount = 0;
            resetTurnTimer();
        } else if (!onlineStarted && screen == SCREEN_GAME
                && gameMode == MODE_ONLINE) {
            screen = SCREEN_LOBBY;
            paused = false;
            chatOpen = false;
            particles.clear();
            message = "Rematch lobby - waiting for the host to start";
        }

        // Animate a single token that advanced; detect captures for effects.
        if (changed && wasStarted && onlineStarted && !animatingToken
                && screen == SCREEN_GAME) {
            int moverSeat = -1;
            int moverToken = -1;
            int moverFrom = 0;
            int moverTo = 0;
            boolean captured = false;
            for (int p = 0; p < 4; p++) {
                for (int t = 0; t < 4; t++) {
                    int from = oldTokens[p][t];
                    int to = onlineTokens[p][t];
                    if ((from == LudoEngine.BASE && to == 0)
                            || (from >= 0 && to > from && to - from <= 6)) {
                        moverSeat = p;
                        moverToken = t;
                        moverFrom = from;
                        moverTo = to;
                    }
                    if (from > 0 && to == LudoEngine.BASE) {
                        captured = true;
                    }
                }
            }
            if (moverSeat >= 0) {
                final int mSeat = moverSeat;
                final int mToken = moverToken;
                final boolean wasCapture = captured;
                startTokenAnimation(moverSeat, moverToken, moverFrom, moverTo,
                        new Runnable() {
                            @Override
                            public void run() {
                                if (wasCapture) {
                                    onMoveEffects(mSeat, mToken, 1, false,
                                            onlineWinner == mSeat);
                                }
                                checkWinnerRewards();
                            }
                        });
            } else if (captured) {
                shakeUntil = System.currentTimeMillis() + 280;
                vibrate(70);
            }
        }
        onlineVersion = version;
        if (onlineWinner != -1) checkWinnerRewards();
    }

    // ---------------------------------------------------------- animation

    private void animateDice(final int finalValue, final Runnable done) {
        playTone(ToneGenerator.TONE_PROP_BEEP, 120);
        diceRollingUntil = System.currentTimeMillis() + 480;
        view.invalidate();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (paused || !activityResumed) {
                    handler.postDelayed(this, 400);
                    return;
                }
                displayDice = finalValue;
                diceRollingUntil = 0;
                view.invalidate();
                if (done != null) done.run();
            }
        }, 500);
    }

    /** Animates a token step by step along its progress path. */
    private void startTokenAnimation(int player, int token, int from, int to,
                                     final Runnable done) {
        animPath.clear();
        if (from == LudoEngine.BASE) {
            animPath.add(LudoEngine.tokenPosition(player, token, LudoEngine.BASE));
            animPath.add(LudoEngine.tokenPosition(player, token, 0));
        } else {
            for (int progress = from; progress <= to; progress++) {
                animPath.add(LudoEngine.tokenPosition(player, token, progress));
            }
        }
        animPlayer = player;
        animToken = token;
        animatingToken = true;
        animStartMs = System.currentTimeMillis();
        view.invalidate();
        long duration = Math.max(1, animPath.size() - 1) * ANIM_STEP_MS;
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (paused || !activityResumed) {
                    handler.postDelayed(this, 400);
                    return;
                }
                animatingToken = false;
                animPlayer = -1;
                animToken = -1;
                view.invalidate();
                if (done != null) done.run();
            }
        }, duration + 30);
    }

    /** Current visual grid position of the animating token, or null. */
    private float[] animatedPosition() {
        if (!animatingToken || animPath.size() < 2) return null;
        long elapsed = System.currentTimeMillis() - animStartMs;
        float steps = elapsed / (float) ANIM_STEP_MS;
        int index = (int) steps;
        if (index >= animPath.size() - 1) {
            return animPath.get(animPath.size() - 1);
        }
        float fraction = steps - index;
        float[] a = animPath.get(index);
        float[] b = animPath.get(index + 1);
        float hop = (float) Math.sin(fraction * Math.PI) * 0.16f;
        return new float[]{a[0] + (b[0] - a[0]) * fraction,
                           a[1] + (b[1] - a[1]) * fraction - hop};
    }

    // ------------------------------------------------------------- dialogs

    private void showJoinDialog() {
        final EditText input = new EditText(this);
        input.setHint("Room code (6 characters)");
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Join Room")
                .setMessage("Enter the room code your friend shared.")
                .setView(input)
                .setPositiveButton("Join", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String code = input.getText().toString().trim()
                                .toUpperCase();
                        if (code.length() < 4) {
                            toast("Enter a valid room code");
                            return;
                        }
                        joinRoom(code);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditNameDialog() {
        final EditText input = new EditText(this);
        input.setHint("Your name");
        input.setText(playerName);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Profile Name")
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        playerName = input.getText().toString().trim();
                        if (playerName.isEmpty()) playerName = "SYBER";
                        if (playerName.length() > 20) {
                            playerName = playerName.substring(0, 20);
                        }
                        savePrefs();
                        view.invalidate();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditServerDialog() {
        final EditText input = new EditText(this);
        input.setHint("Server URL, e.g. http://1.2.3.4:8765");
        input.setText(serverUrl);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        new AlertDialog.Builder(this)
                .setTitle("Game Server")
                .setMessage("Address of your SYBER Ludo server "
                        + "(server/ folder of the project).")
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        serverUrl = input.getText().toString().trim();
                        if (serverUrl.isEmpty()) serverUrl = DEFAULT_SERVER;
                        savePrefs();
                        toast("Server saved");
                        view.invalidate();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditLocalNameDialog(final int seat) {
        final EditText input = new EditText(this);
        input.setHint("Player name");
        input.setText(localNames[seat]);
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(LudoEngine.PLAYER_NAMES[seat] + " Player Name")
                .setView(input)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (!name.isEmpty()) {
                            localNames[seat] = name.length() > 20
                                    ? name.substring(0, 20) : name;
                        }
                        view.invalidate();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showResignConfirm() {
        new AlertDialog.Builder(this)
                .setTitle("Resign?")
                .setMessage("The computer will take over your seat. "
                        + "This cannot be undone.")
                .setPositiveButton("Resign", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (gameMode == MODE_ONLINE) {
                            resignOnline();
                        } else {
                            resignLocal();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // -------------------------------------------------------------- drawing

    private class GameView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Home
        private final RectF profileRect = new RectF();
        private final RectF coinsRect = new RectF();
        private final RectF gemsRect = new RectF();
        private final RectF[] modeCards = new RectF[4];
        private final RectF[] homeButtons = new RectF[3];
        // Setup
        private final RectF[] countRects = new RectF[3];
        private final RectF[] setupRowRects = new RectF[4];
        private final RectF[] setupToggleRects = new RectF[4];
        private final RectF startSetupRect = new RectF();
        private final RectF backRect = new RectF();
        // Settings
        private final RectF[] settingsRows = new RectF[5];
        private final RectF[] themeRects = new RectF[3];
        // Lobby / game
        private final RectF startButtonRect = new RectF();
        private final RectF leaveButtonRect = new RectF();
        private final RectF diceRect = new RectF();
        private final RectF pauseButtonRect = new RectF();
        private final RectF chatButtonRect = new RectF();
        private final RectF[] chipRects = new RectF[4];
        private final RectF playAgainRect = new RectF();
        private final RectF winnerMenuRect = new RectF();
        private final RectF[] pauseButtons = new RectF[6];
        private final RectF[] chatQuickRects = new RectF[QUICK_MESSAGES.length];
        private final RectF[] chatEmojiRects = new RectF[EMOJIS.length];
        private final RectF chatCloseRect = new RectF();
        private final float[][][] tokenCenters = new float[4][4][2];
        private float tokenRadius = 10f;
        private float boardLeft;
        private float boardTop;
        private float cell;

        GameView(Context context) {
            super(context);
            for (int i = 0; i < modeCards.length; i++) modeCards[i] = new RectF();
            for (int i = 0; i < homeButtons.length; i++) homeButtons[i] = new RectF();
            for (int i = 0; i < countRects.length; i++) countRects[i] = new RectF();
            for (int i = 0; i < 4; i++) {
                setupRowRects[i] = new RectF();
                setupToggleRects[i] = new RectF();
                chipRects[i] = new RectF();
            }
            for (int i = 0; i < settingsRows.length; i++) settingsRows[i] = new RectF();
            for (int i = 0; i < themeRects.length; i++) themeRects[i] = new RectF();
            for (int i = 0; i < pauseButtons.length; i++) pauseButtons[i] = new RectF();
            for (int i = 0; i < chatQuickRects.length; i++) chatQuickRects[i] = new RectF();
            for (int i = 0; i < chatEmojiRects.length; i++) chatEmojiRects[i] = new RectF();
        }

        private float dp(float value) {
            return value * getResources().getDisplayMetrics().density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            updateParticles();
            drawBackground(canvas);
            boolean shake = screen == SCREEN_GAME
                    && System.currentTimeMillis() < shakeUntil;
            if (shake) {
                canvas.save();
                canvas.translate(dp(random.nextInt(7) - 3),
                        dp(random.nextInt(7) - 3));
            }
            if (screen == SCREEN_MENU) {
                drawHome(canvas);
            } else if (screen == SCREEN_SETUP) {
                drawSetup(canvas);
            } else if (screen == SCREEN_SETTINGS) {
                drawSettings(canvas);
            } else if (screen == SCREEN_HOWTO) {
                drawHowTo(canvas);
            } else if (screen == SCREEN_LOBBY) {
                drawLobby(canvas);
            } else {
                drawGame(canvas);
            }
            if (shake) canvas.restore();
            drawParticles(canvas);
            if (chatOpen && (screen == SCREEN_GAME || screen == SCREEN_LOBBY)) {
                drawChatPanel(canvas);
            }
            // Keep pulse / dice / particle animations smooth.
            postInvalidateDelayed(50);
        }

        private void drawBackground(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    THEME_BG[themeIndex][0], THEME_BG[themeIndex][1],
                    Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            int[] alphas = {40, 34, 34, 40};
            float[][] spots = {{0.08f, 0.10f}, {0.94f, 0.16f},
                               {0.90f, 0.88f}, {0.06f, 0.82f}};
            for (int i = 0; i < 4; i++) {
                paint.setColor(PLAYER_COLORS[i]);
                paint.setAlpha(alphas[i]);
                canvas.drawCircle(w * spots[i][0], h * spots[i][1], dp(72), paint);
            }
            paint.setAlpha(255);
        }

        private void drawText(Canvas canvas, String text, float x, float y,
                              float sizeDp, int color, boolean bold,
                              Paint.Align align) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setTextSize(dp(sizeDp));
            paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            paint.setTextAlign(align);
            canvas.drawText(text, x, y, paint);
        }

        private String truncate(String text, float maxWidth, float sizeDp) {
            paint.setTextSize(dp(sizeDp));
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            if (paint.measureText(text) <= maxWidth) return text;
            String result = text;
            while (result.length() > 1
                    && paint.measureText(result + "…") > maxWidth) {
                result = result.substring(0, result.length() - 1);
            }
            return result + "…";
        }

        private void drawButton(Canvas canvas, RectF rect, String label,
                                int color, boolean enabled) {
            drawButton(canvas, rect, label, color, enabled, 18);
        }

        private void drawButton(Canvas canvas, RectF rect, String label,
                                int color, boolean enabled, float textSize) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(90, 0, 0, 0));
            RectF shadow = new RectF(rect.left, rect.top + dp(4),
                    rect.right, rect.bottom + dp(4));
            canvas.drawRoundRect(shadow, dp(16), dp(16), paint);
            paint.setColor(enabled ? color : Color.rgb(100, 100, 120));
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(Color.argb(130, 255, 255, 255));
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.FILL);
            float textY = rect.centerY() + dp(textSize * 0.36f);
            drawText(canvas, label, rect.centerX(), textY, textSize,
                    Color.WHITE, true, Paint.Align.CENTER);
        }

        private void drawParticles(Canvas canvas) {
            long now = System.currentTimeMillis();
            paint.setStyle(Paint.Style.FILL);
            for (Particle p : particles) {
                float age = (now - p.bornMs) / (float) p.lifeMs;
                int alpha = (int) (255 * Math.max(0f, 1f - age));
                paint.setColor(p.color);
                paint.setAlpha(alpha);
                if (p.confetti) {
                    canvas.save();
                    canvas.rotate((now / 6 + (int) (p.x * 10)) % 360, p.x, p.y);
                    canvas.drawRect(p.x - p.size / 2, p.y - p.size / 4,
                            p.x + p.size / 2, p.y + p.size / 4, paint);
                    canvas.restore();
                } else {
                    canvas.drawCircle(p.x, p.y, p.size, paint);
                }
            }
            paint.setAlpha(255);
        }

        // ---------------------------------------------------------- home

        private void drawHome(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;

            // Top bar: profile chip + coins + gems.
            float pillW = dp(86);
            float profileW = Math.min(dp(190),
                    w - dp(14) - pillW * 2 - dp(30));
            profileRect.set(dp(14), dp(14), dp(14) + profileW,
                    dp(14) + dp(52));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(210, 255, 255, 255));
            canvas.drawRoundRect(profileRect, dp(26), dp(26), paint);
            paint.setColor(PLAYER_COLORS[0]);
            canvas.drawCircle(profileRect.left + dp(27), profileRect.centerY(),
                    dp(20), paint);
            String initial = playerName.isEmpty() ? "S"
                    : playerName.substring(0, 1).toUpperCase();
            drawText(canvas, initial, profileRect.left + dp(27),
                    profileRect.centerY() + dp(8), 22, Color.WHITE, true,
                    Paint.Align.CENTER);
            drawText(canvas,
                    truncate(playerName, profileRect.width() - dp(62), 16),
                    profileRect.left + dp(54), profileRect.centerY() - dp(2),
                    16, Color.rgb(35, 35, 60), true, Paint.Align.LEFT);
            drawText(canvas, "Level " + profileLevel() + "  •  " + wins + " wins",
                    profileRect.left + dp(54), profileRect.centerY() + dp(16),
                    12, Color.rgb(110, 110, 140), false, Paint.Align.LEFT);

            gemsRect.set(w - dp(14) - pillW, dp(18), w - dp(14), dp(18) + dp(40));
            coinsRect.set(gemsRect.left - dp(8) - pillW, dp(18),
                    gemsRect.left - dp(8), dp(18) + dp(40));
            drawWalletPill(canvas, coinsRect, Color.rgb(255, 193, 7),
                    String.valueOf(coins), true);
            drawWalletPill(canvas, gemsRect, Color.rgb(0, 200, 220),
                    String.valueOf(gems), false);

            // Decorative mini board + dice + title.
            float artY = dp(84);
            float mini = Math.min(dp(150), w * 0.38f);
            drawMiniBoard(canvas, cx - mini / 2f, artY, mini);
            RectF homeDice = new RectF(cx + mini / 2f - dp(26),
                    artY + mini - dp(52), cx + mini / 2f + dp(30),
                    artY + mini + dp(4));
            drawDice(canvas, homeDice, 6, false);
            drawText(canvas, "SYBER LUDO", cx, artY + mini + dp(52), 40,
                    THEME_TEXT[themeIndex], true, Paint.Align.CENTER);
            drawText(canvas, "Computer  •  Local  •  Online Rooms", cx,
                    artY + mini + dp(78), 15, THEME_SUBTEXT[themeIndex],
                    false, Paint.Align.CENTER);

            // Mode cards 2x2.
            String[] titles = {"VS Computer", "Local Multiplayer",
                    "Online Multiplayer", "Private Room"};
            String[] subs = {"Play against AI", "Pass & play with friends",
                    "Quick match online", "Create room & share code"};
            int[] colors = {Color.rgb(229, 57, 53), Color.rgb(251, 140, 0),
                    Color.rgb(67, 160, 71), Color.rgb(30, 136, 229)};
            float margin = dp(18);
            float gap = dp(14);
            float cardW = (w - margin * 2 - gap) / 2f;
            float cardH = dp(104);
            float cardsTop = artY + mini + dp(96);
            for (int i = 0; i < 4; i++) {
                float left = margin + (i % 2) * (cardW + gap);
                float top = cardsTop + (i / 2) * (cardH + gap);
                modeCards[i].set(left, top, left + cardW, top + cardH);
                drawModeCard(canvas, modeCards[i], titles[i], subs[i],
                        colors[i], i);
            }

            // Bottom row: Join / How to Play / Settings.
            String[] labels = {"Join Room", "How to Play", "Settings"};
            float rowTop = cardsTop + 2 * (cardH + gap) + dp(4);
            float btnW = (w - margin * 2 - gap * 2) / 3f;
            for (int i = 0; i < 3; i++) {
                float left = margin + i * (btnW + gap);
                homeButtons[i].set(left, rowTop, left + btnW, rowTop + dp(52));
                drawButton(canvas, homeButtons[i], labels[i],
                        Color.rgb(84, 70, 140), true, 15);
            }
            drawText(canvas, "Server: " + normalizedServerUrl(), cx,
                    Math.min(h - dp(20), rowTop + dp(82)), 12,
                    THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);
        }

        private void drawWalletPill(Canvas canvas, RectF rect, int color,
                                    String value, boolean coin) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(210, 20, 20, 45));
            canvas.drawRoundRect(rect, dp(20), dp(20), paint);
            paint.setColor(color);
            canvas.drawCircle(rect.left + dp(20), rect.centerY(), dp(12), paint);
            drawText(canvas, coin ? "C" : "G", rect.left + dp(20),
                    rect.centerY() + dp(5), 13, Color.WHITE, true,
                    Paint.Align.CENTER);
            drawText(canvas, value, rect.left + dp(40),
                    rect.centerY() + dp(6), 16, Color.WHITE, true,
                    Paint.Align.LEFT);
            drawText(canvas, "+", rect.right - dp(14), rect.centerY() + dp(7),
                    20, Color.rgb(140, 230, 140), true, Paint.Align.CENTER);
        }

        private void drawMiniBoard(Canvas canvas, float left, float top,
                                   float size) {
            RectF board = new RectF(left, top, left + size, top + size);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(100, 0, 0, 0));
            canvas.drawRoundRect(new RectF(left, top + dp(5), left + size,
                    top + size + dp(5)), dp(14), dp(14), paint);
            paint.setColor(THEME_BOARD[themeIndex]);
            canvas.drawRoundRect(board, dp(14), dp(14), paint);
            float quad = size * 0.40f;
            float[][] corners = {{left, top}, {left + size - quad, top},
                    {left + size - quad, top + size - quad},
                    {left, top + size - quad}};
            for (int i = 0; i < 4; i++) {
                paint.setColor(PLAYER_COLORS[i]);
                RectF q = new RectF(corners[i][0] + dp(5), corners[i][1] + dp(5),
                        corners[i][0] + quad - dp(5), corners[i][1] + quad - dp(5));
                canvas.drawRoundRect(q, dp(10), dp(10), paint);
                paint.setColor(Color.WHITE);
                canvas.drawCircle(q.centerX() - quad * 0.18f,
                        q.centerY() - quad * 0.18f, quad * 0.13f, paint);
                canvas.drawCircle(q.centerX() + quad * 0.18f,
                        q.centerY() + quad * 0.18f, quad * 0.13f, paint);
            }
            // Cross track dots.
            paint.setColor(THEME_CELL_BORDER[themeIndex]);
            for (int i = 0; i < 7; i++) {
                float pos = left + size * (0.08f + i * 0.14f);
                canvas.drawCircle(pos, top + size / 2f, dp(3.2f), paint);
                canvas.drawCircle(left + size / 2f, top + size * (0.08f + i * 0.14f),
                        dp(3.2f), paint);
            }
            drawStar(canvas, left + size / 2f, top + size / 2f, dp(15),
                    Color.rgb(245, 166, 35));
        }

        private void drawModeCard(Canvas canvas, RectF rect, String title,
                                  String sub, int color, int index) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(90, 0, 0, 0));
            canvas.drawRoundRect(new RectF(rect.left, rect.top + dp(5),
                    rect.right, rect.bottom + dp(5)), dp(20), dp(20), paint);
            paint.setShader(new LinearGradient(rect.left, rect.top,
                    rect.right, rect.bottom, color,
                    PLAYER_DARK[index], Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, dp(20), dp(20), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(Color.argb(140, 255, 255, 255));
            canvas.drawRoundRect(rect, dp(20), dp(20), paint);
            paint.setStyle(Paint.Style.FILL);
            // Icon: token for computer/local, dice-ish for online, lock-ish room.
            float iconX = rect.left + dp(34);
            float iconY = rect.top + dp(36);
            if (index == 0 || index == 1) {
                drawToken(canvas, iconX, iconY, dp(19), index, false);
                if (index == 1) {
                    drawToken(canvas, iconX + dp(30), iconY, dp(19), 3, false);
                }
            } else {
                RectF dice = new RectF(iconX - dp(19), iconY - dp(19),
                        iconX + dp(19), iconY + dp(19));
                drawDice(canvas, dice, index == 2 ? 6 : 4, false);
            }
            drawText(canvas, truncate(title, rect.width() - dp(24), 17),
                    rect.left + dp(16), rect.bottom - dp(38),
                    17, Color.WHITE, true, Paint.Align.LEFT);
            drawText(canvas, truncate(sub, rect.width() - dp(24), 12),
                    rect.left + dp(16), rect.bottom - dp(16), 12,
                    Color.argb(225, 255, 255, 255), false, Paint.Align.LEFT);
        }

        // --------------------------------------------------------- setup

        private void drawSetup(Canvas canvas) {
            int w = getWidth();
            float cx = w / 2f;
            drawText(canvas,
                    setupMode == MODE_COMPUTER ? "VS Computer" : "Local Multiplayer",
                    cx, dp(58), 30, THEME_TEXT[themeIndex], true,
                    Paint.Align.CENTER);
            drawText(canvas, "How many players?", cx, dp(88), 16,
                    THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);

            float segW = Math.min(w - dp(64), dp(340));
            float segH = dp(52);
            float segLeft = cx - segW / 2f;
            for (int i = 0; i < 3; i++) {
                int count = i + 2;
                countRects[i].set(segLeft + i * (segW / 3f), dp(104),
                        segLeft + (i + 1) * (segW / 3f), dp(104) + segH);
                boolean selected = setupCount == count;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(selected ? Color.rgb(255, 160, 0)
                        : Color.argb(120, 255, 255, 255));
                canvas.drawRoundRect(countRects[i], dp(14), dp(14), paint);
                drawText(canvas, count + " Players", countRects[i].centerX(),
                        countRects[i].centerY() + dp(6), 16,
                        selected ? Color.WHITE : THEME_TEXT[themeIndex],
                        true, Paint.Align.CENTER);
            }

            if (setupMode == MODE_COMPUTER) {
                drawText(canvas, "Tap a row to choose your colour", cx, dp(188),
                        14, THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);
            } else {
                drawText(canvas, "Tap Human/AI to switch, tap a name to edit", cx,
                        dp(188), 14, THEME_SUBTEXT[themeIndex], false,
                        Paint.Align.CENTER);
            }

            boolean[] active = setupActiveSeats();
            float rowW = Math.min(w - dp(48), dp(430));
            float rowH = dp(62);
            float top = dp(204);
            int rowIndex = 0;
            for (int seat = 0; seat < 4; seat++) {
                setupRowRects[seat].setEmpty();
                setupToggleRects[seat].setEmpty();
                if (!active[seat]) continue;
                RectF row = setupRowRects[seat];
                row.set(cx - rowW / 2f, top + rowIndex * (rowH + dp(12)),
                        cx + rowW / 2f, top + rowIndex * (rowH + dp(12)) + rowH);
                rowIndex++;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(THEME_PANEL[themeIndex]);
                canvas.drawRoundRect(row, dp(16), dp(16), paint);
                boolean isYou = setupMode == MODE_COMPUTER
                        && seat == setupHumanSeat;
                if (isYou) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(3));
                    paint.setColor(Color.rgb(255, 193, 7));
                    canvas.drawRoundRect(row, dp(16), dp(16), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                drawToken(canvas, row.left + dp(38), row.centerY(), dp(21),
                        seat, false);
                String name;
                String role;
                if (setupMode == MODE_COMPUTER) {
                    name = isYou ? playerName
                            : "Computer " + LudoEngine.PLAYER_NAMES[seat];
                    role = isYou ? "You" : "Computer";
                } else if (localSeatAi[seat]) {
                    name = "Computer " + LudoEngine.PLAYER_NAMES[seat];
                    role = "AI";
                } else {
                    name = seat == 0 ? playerName : localNames[seat];
                    role = "Human";
                }
                drawText(canvas, truncate(name, rowW - dp(190), 17),
                        row.left + dp(72), row.centerY() - dp(2), 17,
                        THEME_PANEL_TEXT[themeIndex], true, Paint.Align.LEFT);
                drawText(canvas, LudoEngine.PLAYER_NAMES[seat], row.left + dp(72),
                        row.centerY() + dp(18), 13, PLAYER_DARK[seat], true,
                        Paint.Align.LEFT);
                RectF toggle = setupToggleRects[seat];
                toggle.set(row.right - dp(112), row.centerY() - dp(20),
                        row.right - dp(14), row.centerY() + dp(20));
                boolean humanRole = "You".equals(role) || "Human".equals(role);
                paint.setColor(humanRole ? Color.rgb(67, 160, 71)
                        : Color.rgb(120, 120, 150));
                canvas.drawRoundRect(toggle, dp(20), dp(20), paint);
                drawText(canvas, role, toggle.centerX(),
                        toggle.centerY() + dp(6), 15, Color.WHITE, true,
                        Paint.Align.CENTER);
            }

            float buttonW = Math.min(w - dp(64), dp(360));
            float startTop = top + rowIndex * (rowH + dp(12)) + dp(16);
            startSetupRect.set(cx - buttonW / 2f, startTop,
                    cx + buttonW / 2f, startTop + dp(60));
            drawButton(canvas, startSetupRect, "Start Game",
                    Color.rgb(67, 160, 71), true, 20);
            backRect.set(cx - buttonW / 2f, startTop + dp(76),
                    cx + buttonW / 2f, startTop + dp(76) + dp(52));
            drawButton(canvas, backRect, "Back", Color.rgb(84, 70, 140),
                    true, 17);
        }

        // ------------------------------------------------------ settings

        private void drawSettings(Canvas canvas) {
            int w = getWidth();
            float cx = w / 2f;
            drawText(canvas, "Settings", cx, dp(58), 30,
                    THEME_TEXT[themeIndex], true, Paint.Align.CENTER);

            float rowW = Math.min(w - dp(48), dp(440));
            float rowH = dp(58);
            float top = dp(84);
            String[] labels = {"Profile name", "Game server", "Sound effects",
                    "Background music", "Vibration"};
            String[] values = {playerName, normalizedServerUrl(),
                    soundOn ? "ON" : "OFF", musicOn ? "ON" : "OFF",
                    vibrationOn ? "ON" : "OFF"};
            for (int i = 0; i < labels.length; i++) {
                RectF row = settingsRows[i];
                row.set(cx - rowW / 2f, top + i * (rowH + dp(12)),
                        cx + rowW / 2f, top + i * (rowH + dp(12)) + rowH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(THEME_PANEL[themeIndex]);
                canvas.drawRoundRect(row, dp(16), dp(16), paint);
                drawText(canvas, labels[i], row.left + dp(18),
                        row.centerY() + dp(6), 16,
                        THEME_PANEL_TEXT[themeIndex], true, Paint.Align.LEFT);
                boolean toggle = i >= 2;
                boolean on = (i == 2 && soundOn) || (i == 3 && musicOn)
                        || (i == 4 && vibrationOn);
                if (toggle) {
                    RectF pill = new RectF(row.right - dp(82),
                            row.centerY() - dp(18), row.right - dp(16),
                            row.centerY() + dp(18));
                    paint.setColor(on ? Color.rgb(67, 160, 71)
                            : Color.rgb(150, 150, 170));
                    canvas.drawRoundRect(pill, dp(18), dp(18), paint);
                    drawText(canvas, values[i], pill.centerX(),
                            pill.centerY() + dp(6), 15, Color.WHITE, true,
                            Paint.Align.CENTER);
                } else {
                    drawText(canvas,
                            truncate(values[i], rowW * 0.48f, 14),
                            row.right - dp(18), row.centerY() + dp(5), 14,
                            Color.rgb(90, 90, 130), true, Paint.Align.RIGHT);
                }
            }

            float themeTop = top + labels.length * (rowH + dp(12)) + dp(14);
            drawText(canvas, "Board theme", cx, themeTop, 17,
                    THEME_TEXT[themeIndex], true, Paint.Align.CENTER);
            float chipW = (rowW - dp(24)) / 3f;
            for (int i = 0; i < 3; i++) {
                float left = cx - rowW / 2f + i * (chipW + dp(12));
                themeRects[i].set(left, themeTop + dp(14), left + chipW,
                        themeTop + dp(14) + dp(76));
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(left, themeTop,
                        left + chipW, themeTop + dp(90),
                        THEME_BG[i][0], THEME_BG[i][1], Shader.TileMode.CLAMP));
                canvas.drawRoundRect(themeRects[i], dp(16), dp(16), paint);
                paint.setShader(null);
                paint.setColor(THEME_BOARD[i]);
                canvas.drawRoundRect(new RectF(left + dp(12),
                        themeTop + dp(26), left + chipW - dp(12),
                        themeTop + dp(58)), dp(8), dp(8), paint);
                for (int c = 0; c < 4; c++) {
                    paint.setColor(PLAYER_COLORS[c]);
                    canvas.drawCircle(left + chipW / 2f + (c - 1.5f) * dp(18),
                            themeTop + dp(42), dp(6), paint);
                }
                if (i == themeIndex) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(3.5f));
                    paint.setColor(Color.rgb(255, 193, 7));
                    canvas.drawRoundRect(themeRects[i], dp(16), dp(16), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                drawText(canvas, THEME_NAMES[i], themeRects[i].centerX(),
                        themeRects[i].bottom + dp(20), 13,
                        THEME_TEXT[themeIndex], true, Paint.Align.CENTER);
            }

            float backTop = themeTop + dp(14) + dp(76) + dp(36);
            backRect.set(cx - rowW / 2f, backTop, cx + rowW / 2f,
                    backTop + dp(54));
            drawButton(canvas, backRect, "Back", Color.rgb(84, 70, 140),
                    true, 17);
        }

        // ------------------------------------------------------ how to play

        private void drawHowTo(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;
            drawText(canvas, "How to Play", cx, dp(58), 30,
                    THEME_TEXT[themeIndex], true, Paint.Align.CENTER);
            float cardW = Math.min(w - dp(40), dp(460));
            RectF card = new RectF(cx - cardW / 2f, dp(82),
                    cx + cardW / 2f, h - dp(110));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(THEME_PANEL[themeIndex]);
            canvas.drawRoundRect(card, dp(20), dp(20), paint);
            String[] lines = {
                    "Goal: bring all 4 tokens home first.",
                    "",
                    "• Roll a 6 to bring a token out of base.",
                    "• Tap a glowing token to move it.",
                    "• Landing on an opponent sends their",
                    "   token back to base.",
                    "• Star cells are safe - no capture there.",
                    "• Extra turn for a 6, a capture, or",
                    "   bringing a token home.",
                    "• Three sixes in a row loses the turn.",
                    "• An exact roll is needed to finish.",
                    "• If you idle 15 seconds, the game",
                    "   auto-rolls / auto-moves for you.",
                    "",
                    "Modes",
                    "• VS Computer: 2-4 players vs AI.",
                    "• Local: pass & play, seats can be AI.",
                    "• Online: quick match with anyone.",
                    "• Private Room: share the code.",
                    "",
                    "Win coins: +200 offline, +500 online."};
            float lineH = Math.min(dp(25),
                    (card.height() - dp(44)) / lines.length);
            float y = card.top + dp(34);
            for (String line : lines) {
                boolean heading = line.equals("Modes")
                        || line.startsWith("Goal:");
                drawText(canvas, line, card.left + dp(22), y,
                        heading ? 17 : 15, THEME_PANEL_TEXT[themeIndex],
                        heading, Paint.Align.LEFT);
                y += lineH;
            }
            backRect.set(cx - cardW / 2f, h - dp(92), cx + cardW / 2f,
                    h - dp(38));
            drawButton(canvas, backRect, "Back", Color.rgb(84, 70, 140),
                    true, 17);
        }

        // ---------------------------------------------------------- lobby

        private void drawLobby(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;
            drawText(canvas, roomPrivate ? "Private Room" : "Online Room",
                    cx, dp(56), 30, THEME_TEXT[themeIndex], true,
                    Paint.Align.CENTER);
            drawText(canvas, "Room Code", cx, dp(92), 15,
                    THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);
            drawText(canvas, roomCode, cx, dp(142), 46,
                    Color.rgb(255, 213, 79), true, Paint.Align.CENTER);
            drawText(canvas, "Share this code with your friends", cx, dp(170),
                    14, THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);

            float rowW = Math.min(w - dp(48), dp(420));
            float rowH = dp(54);
            float top = dp(192);
            for (int seat = 0; seat < 4; seat++) {
                RectF row = new RectF(cx - rowW / 2f,
                        top + seat * (rowH + dp(12)), cx + rowW / 2f,
                        top + seat * (rowH + dp(12)) + rowH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(THEME_PANEL[themeIndex]);
                canvas.drawRoundRect(row, dp(14), dp(14), paint);
                drawToken(canvas, row.left + dp(34), row.centerY(), dp(18),
                        seat, false);
                String label;
                if ("empty".equals(onlineTypes[seat])) {
                    label = "Waiting for player...";
                } else {
                    label = onlineNames[seat]
                            + (seat == yourSeat ? " (You)" : "")
                            + (seat == hostSeat ? "  •  Host" : "");
                }
                drawText(canvas, truncate(label, rowW - dp(170), 16),
                        row.left + dp(66), row.centerY() + dp(6), 16,
                        THEME_PANEL_TEXT[themeIndex], true, Paint.Align.LEFT);
                drawText(canvas, LudoEngine.PLAYER_NAMES[seat],
                        row.right - dp(16), row.centerY() + dp(6), 14,
                        PLAYER_DARK[seat], true, Paint.Align.RIGHT);
            }

            float buttonW = Math.min(w - dp(56), dp(380));
            float buttonTop = top + 4 * (rowH + dp(12)) + dp(16);
            startButtonRect.set(cx - buttonW / 2f, buttonTop,
                    cx + buttonW / 2f, buttonTop + dp(58));
            if (yourSeat == hostSeat) {
                drawButton(canvas, startButtonRect, "Start Game",
                        Color.rgb(67, 160, 71), true, 19);
                drawText(canvas, "Empty seats will be played by the computer",
                        cx, buttonTop + dp(84), 13,
                        THEME_SUBTEXT[themeIndex], false, Paint.Align.CENTER);
            } else {
                startButtonRect.setEmpty();
                drawText(canvas, "Waiting for the host to start...", cx,
                        buttonTop + dp(34), 16, THEME_TEXT[themeIndex],
                        true, Paint.Align.CENTER);
            }
            float halfW = (buttonW - dp(12)) / 2f;
            chatButtonRect.set(cx - buttonW / 2f, h - dp(96),
                    cx - buttonW / 2f + halfW, h - dp(38));
            drawButton(canvas, chatButtonRect, "Chat",
                    Color.rgb(94, 53, 177), true, 17);
            leaveButtonRect.set(cx + dp(6), h - dp(96),
                    cx + buttonW / 2f, h - dp(38));
            drawButton(canvas, leaveButtonRect, "Leave Room",
                    Color.rgb(160, 40, 60), true, 16);
        }

        // ---------------------------------------------------------- game

        private int[][] currentTokens() {
            return gameMode == MODE_ONLINE ? onlineTokens : engine.tokens;
        }

        private int currentTurn() {
            return gameMode == MODE_ONLINE ? onlineTurn : engine.turn;
        }

        private int currentDice() {
            if (System.currentTimeMillis() < diceRollingUntil) {
                return random.nextInt(6) + 1;
            }
            int value = gameMode == MODE_ONLINE ? onlineDice : engine.dice;
            return value >= 1 && value <= 6 ? value : displayDice;
        }

        private boolean canHumanRoll() {
            if (animatingToken || paused || currentWinner() != -1) return false;
            if (gameMode == MODE_ONLINE) {
                return onlineStarted && onlineTurn == yourSeat
                        && "roll".equals(onlinePhase)
                        && yourSeat >= 0
                        && "human".equals(onlineTypes[yourSeat]);
            }
            return isHumanLocalTurn() && engine.phase == LudoEngine.PHASE_ROLL;
        }

        private boolean isMovable(int player, int token) {
            if (animatingToken || paused) return false;
            if (gameMode == MODE_ONLINE) {
                return onlineTurn == yourSeat && player == yourSeat
                        && "move".equals(onlinePhase) && onlineMovable[token];
            }
            return player == engine.turn && isHumanLocalTurn()
                    && engine.phase == LudoEngine.PHASE_MOVE
                    && LudoEngine.canMoveToken(engine.tokens, player, token,
                            engine.dice);
        }

        private int currentWinner() {
            return gameMode == MODE_ONLINE ? onlineWinner : engine.winner;
        }

        private String nameFor(int seat) {
            return gameMode == MODE_ONLINE ? onlineNames[seat] : seatNames[seat];
        }

        private boolean seatInGame(int seat) {
            return gameMode == MODE_ONLINE || seatActive[seat];
        }

        private void drawGame(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float boardSize = Math.min(w - dp(16), h - dp(330));
            boardLeft = (w - boardSize) / 2f;
            boardTop = dp(96);
            cell = boardSize / 15f;
            tokenRadius = cell * 0.40f;

            String title = gameMode == MODE_ONLINE
                    ? "SYBER LUDO  •  " + roomCode
                    : gameMode == MODE_LOCAL ? "SYBER LUDO  •  Local"
                    : "SYBER LUDO  •  VS Computer";
            drawText(canvas, title, dp(16), dp(38), 18,
                    THEME_TEXT[themeIndex], true, Paint.Align.LEFT);
            pauseButtonRect.set(w - dp(96), dp(14), w - dp(14), dp(52));
            drawButton(canvas, pauseButtonRect, "❚❚ Pause",
                    Color.rgb(84, 70, 140), true, 15);

            float chipW = boardSize / 2f - dp(4);
            drawPlayerChip(canvas, 0, boardLeft, dp(60), chipW);
            drawPlayerChip(canvas, 1, boardLeft + boardSize / 2f + dp(4),
                    dp(60), chipW);

            drawBoard(canvas);

            float belowBoard = boardTop + boardSize + dp(10);
            drawPlayerChip(canvas, 3, boardLeft, belowBoard, chipW);
            drawPlayerChip(canvas, 2, boardLeft + boardSize / 2f + dp(4),
                    belowBoard, chipW);

            float controlsTop = belowBoard + dp(48);
            float diceSize = dp(74);
            diceRect.set(w / 2f - diceSize / 2f, controlsTop,
                    w / 2f + diceSize / 2f, controlsTop + diceSize);
            drawDice(canvas, diceRect, currentDice(), canHumanRoll());
            if (canHumanRoll()) {
                drawText(canvas, "TAP DICE", w / 2f,
                        controlsTop + diceSize + dp(20), 13,
                        Color.rgb(255, 213, 79), true, Paint.Align.CENTER);
            }
            chatButtonRect.set(w - dp(112), controlsTop + dp(10),
                    w - dp(16), controlsTop + dp(62));
            drawButton(canvas, chatButtonRect, "Chat",
                    Color.rgb(94, 53, 177), true, 16);
            drawText(canvas, truncate(message == null ? "" : message,
                            w - dp(32), 16),
                    w / 2f, controlsTop + diceSize + dp(46), 16,
                    THEME_TEXT[themeIndex], true, Paint.Align.CENTER);

            drawBubbles(canvas);
            if (currentWinner() != -1) {
                drawWinnerOverlay(canvas);
            } else if (paused) {
                drawPauseOverlay(canvas);
            }
        }

        private void drawPlayerChip(Canvas canvas, int seat, float left,
                                    float top, float width) {
            RectF chip = chipRects[seat];
            chip.set(left, top, left + width, top + dp(32));
            if (!seatInGame(seat)) return;
            boolean active = currentTurn() == seat && currentWinner() == -1;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active ? Color.WHITE
                    : Color.argb(80, 255, 255, 255));
            canvas.drawRoundRect(chip, dp(16), dp(16), paint);
            if (active) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.5f));
                paint.setColor(PLAYER_COLORS[seat]);
                canvas.drawRoundRect(chip, dp(16), dp(16), paint);
                paint.setStyle(Paint.Style.FILL);
                // Turn timer bar along the chip bottom.
                float fraction = turnTimeFraction();
                paint.setColor(fraction > 0.35f ? Color.rgb(67, 160, 71)
                        : Color.rgb(229, 57, 53));
                RectF bar = new RectF(chip.left + dp(10), chip.bottom - dp(6),
                        chip.left + dp(10) + (chip.width() - dp(20)) * fraction,
                        chip.bottom - dp(2.5f));
                canvas.drawRoundRect(bar, dp(2), dp(2), paint);
            }
            // Avatar with timer ring for the active player.
            float avatarX = chip.left + dp(18);
            float avatarY = chip.centerY();
            paint.setColor(PLAYER_COLORS[seat]);
            canvas.drawCircle(avatarX, avatarY, dp(10), paint);
            String name = nameFor(seat);
            String initial = name.isEmpty() ? "?"
                    : name.substring(0, 1).toUpperCase();
            drawText(canvas, initial, avatarX, avatarY + dp(4.5f), 12,
                    Color.WHITE, true, Paint.Align.CENTER);
            if (active) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(3));
                float fraction = turnTimeFraction();
                paint.setColor(fraction > 0.35f ? Color.rgb(255, 193, 7)
                        : Color.rgb(229, 57, 53));
                RectF ring = new RectF(avatarX - dp(14), avatarY - dp(14),
                        avatarX + dp(14), avatarY + dp(14));
                canvas.drawArc(ring, -90, 360f * fraction, false, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            int finished = 0;
            for (int t = 0; t < 4; t++) {
                if (currentTokens()[seat][t] == LudoEngine.FINISHED) finished++;
            }
            String suffix = "";
            if (gameMode == MODE_ONLINE && onlineResigned[seat]) {
                suffix = " (resigned)";
            } else if (gameMode != MODE_ONLINE && seatAi[seat]) {
                suffix = " (AI)";
            }
            String label = truncate(name + suffix, width - dp(86), 13.5f)
                    + "  ★" + finished + "/4";
            drawText(canvas, label, chip.left + dp(38), chip.centerY() + dp(5),
                    13.5f, active ? Color.rgb(30, 30, 55) : Color.WHITE,
                    true, Paint.Align.LEFT);
        }

        private void drawBubbles(Canvas canvas) {
            long now = System.currentTimeMillis();
            for (int seat = 0; seat < 4; seat++) {
                if (now > bubbleUntil[seat] || bubbleText[seat].isEmpty()) {
                    continue;
                }
                if (!seatInGame(seat)) continue;
                RectF chip = chipRects[seat];
                String text = truncate(bubbleText[seat], dp(150), 14);
                paint.setTextSize(dp(14));
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                float textW = paint.measureText(text);
                float bubbleW = textW + dp(22);
                float bubbleH = dp(34);
                float left = Math.max(dp(8),
                        Math.min(chip.centerX() - bubbleW / 2f,
                                getWidth() - bubbleW - dp(8)));
                boolean topSeat = seat == 0 || seat == 1;
                float top = topSeat ? chip.bottom + dp(8)
                        : chip.top - bubbleH - dp(8);
                RectF bubble = new RectF(left, top, left + bubbleW,
                        top + bubbleH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.WHITE);
                canvas.drawRoundRect(bubble, dp(14), dp(14), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(PLAYER_COLORS[seat]);
                canvas.drawRoundRect(bubble, dp(14), dp(14), paint);
                paint.setStyle(Paint.Style.FILL);
                drawText(canvas, text, bubble.centerX(),
                        bubble.centerY() + dp(5), 14,
                        Color.rgb(35, 35, 60), true, Paint.Align.CENTER);
            }
        }

        private float cellX(float gridX) {
            return boardLeft + gridX * cell;
        }

        private float cellY(float gridY) {
            return boardTop + gridY * cell;
        }

        private void drawBoard(Canvas canvas) {
            float size = cell * 15f;
            RectF board = new RectF(boardLeft, boardTop,
                    boardLeft + size, boardTop + size);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(110, 0, 0, 0));
            canvas.drawRoundRect(new RectF(board.left, board.top + dp(6),
                    board.right, board.bottom + dp(6)), dp(14), dp(14), paint);
            paint.setColor(THEME_BOARD[themeIndex]);
            canvas.drawRoundRect(board, dp(14), dp(14), paint);

            drawBaseQuadrant(canvas, 0, 0, 0);
            drawBaseQuadrant(canvas, 1, 9, 0);
            drawBaseQuadrant(canvas, 2, 9, 9);
            drawBaseQuadrant(canvas, 3, 0, 9);

            for (int i = 0; i < 52; i++) {
                int[] c = LudoEngine.TRACK[i];
                int fill = THEME_CELL[themeIndex];
                for (int p = 0; p < 4; p++) {
                    if (LudoEngine.START_OFFSET[p] == i) fill = PLAYER_COLORS[p];
                }
                drawCell(canvas, c[0], c[1], fill);
                if (LudoEngine.isSafeCell(i)) {
                    boolean isStart = i == 0 || i == 13 || i == 26 || i == 39;
                    drawStar(canvas, cellX(c[0] + 0.5f), cellY(c[1] + 0.5f),
                            cell * 0.30f,
                            isStart ? Color.WHITE
                                    : themeIndex == 1
                                            ? Color.rgb(200, 205, 235)
                                            : Color.rgb(120, 120, 140));
                }
            }
            for (int p = 0; p < 4; p++) {
                for (int i = 0; i < 5; i++) {
                    int[] c = LudoEngine.HOME_COLUMNS[p][i];
                    drawCell(canvas, c[0], c[1], PLAYER_COLORS[p]);
                }
            }
            drawCentre(canvas);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(themeIndex == 1 ? Color.rgb(255, 213, 79)
                    : Color.rgb(60, 60, 85));
            canvas.drawRoundRect(board, dp(14), dp(14), paint);
            paint.setStyle(Paint.Style.FILL);

            drawAllTokens(canvas);
        }

        private void drawCell(Canvas canvas, int col, int row, int fill) {
            RectF rect = new RectF(cellX(col), cellY(row),
                    cellX(col + 1), cellY(row + 1));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill);
            canvas.drawRect(rect, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            paint.setColor(THEME_CELL_BORDER[themeIndex]);
            canvas.drawRect(rect, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawBaseQuadrant(Canvas canvas, int player,
                                      int col, int row) {
            RectF outer = new RectF(cellX(col), cellY(row),
                    cellX(col + 6), cellY(row + 6));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(seatInGame(player) ? PLAYER_COLORS[player]
                    : Color.rgb(150, 150, 160));
            canvas.drawRect(outer, paint);
            RectF inner = new RectF(cellX(col + 1), cellY(row + 1),
                    cellX(col + 5), cellY(row + 5));
            paint.setColor(THEME_INNER[themeIndex]);
            canvas.drawRoundRect(inner, dp(12), dp(12), paint);
            for (int t = 0; t < 4; t++) {
                float[] pos = LudoEngine.BASE_POSITIONS[player][t];
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(PLAYER_COLORS[player]);
                canvas.drawCircle(cellX(pos[0]), cellY(pos[1]),
                        cell * 0.42f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private void drawCentre(Canvas canvas) {
            float left = cellX(6);
            float top = cellY(6);
            float right = cellX(9);
            float bottom = cellY(9);
            float cx = cellX(7.5f);
            float cy = cellY(7.5f);
            float[][][] triangles = {
                    {{left, top}, {left, bottom}, {cx, cy}},
                    {{left, top}, {right, top}, {cx, cy}},
                    {{right, top}, {right, bottom}, {cx, cy}},
                    {{left, bottom}, {right, bottom}, {cx, cy}}
            };
            for (int p = 0; p < 4; p++) {
                Path path = new Path();
                path.moveTo(triangles[p][0][0], triangles[p][0][1]);
                path.lineTo(triangles[p][1][0], triangles[p][1][1]);
                path.lineTo(triangles[p][2][0], triangles[p][2][1]);
                path.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(PLAYER_COLORS[p]);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, dp(0.8f)));
                paint.setColor(THEME_CELL_BORDER[themeIndex]);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, cell * 0.30f, paint);
            drawStar(canvas, cx, cy, cell * 0.22f, Color.rgb(245, 166, 35));
        }

        private void drawStar(Canvas canvas, float cx, float cy,
                              float radius, int color) {
            Path path = new Path();
            for (int i = 0; i < 10; i++) {
                double angle = -Math.PI / 2 + i * Math.PI / 5;
                float r = (i % 2 == 0) ? radius : radius * 0.45f;
                float x = cx + (float) Math.cos(angle) * r;
                float y = cy + (float) Math.sin(angle) * r;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawPath(path, paint);
        }

        private void drawAllTokens(Canvas canvas) {
            int[][] tokens = currentTokens();
            float[] animated = animatedPosition();
            for (int p = 0; p < 4; p++) {
                for (int t = 0; t < 4; t++) {
                    float[] pos;
                    if (animated != null && p == animPlayer && t == animToken) {
                        pos = animated;
                    } else {
                        pos = LudoEngine.tokenPosition(p, t, tokens[p][t]);
                        pos = applyStackOffset(tokens, p, t, pos);
                    }
                    tokenCenters[p][t][0] = cellX(pos[0]);
                    tokenCenters[p][t][1] = cellY(pos[1]);
                }
            }
            for (int pass = 0; pass < 2; pass++) {
                for (int p = 0; p < 4; p++) {
                    if (!seatInGame(p)) continue;
                    for (int t = 0; t < 4; t++) {
                        boolean movable = isMovable(p, t);
                        if ((pass == 1) != movable) continue;
                        float scale = movable
                                ? 1.12f + 0.08f * (float) Math.sin(
                                        System.currentTimeMillis() / 160.0)
                                : 1f;
                        drawToken(canvas, tokenCenters[p][t][0],
                                tokenCenters[p][t][1],
                                tokenRadius * scale, p, movable);
                    }
                }
            }
        }

        private float[] applyStackOffset(int[][] tokens, int player, int token,
                                         float[] pos) {
            int progress = tokens[player][token];
            if (progress == LudoEngine.BASE || progress == LudoEngine.FINISHED) {
                return pos;
            }
            int index = 0;
            int count = 0;
            for (int p = 0; p < 4; p++) {
                if (!seatInGame(p)) continue;
                for (int t = 0; t < 4; t++) {
                    float[] other = LudoEngine.tokenPosition(p, t, tokens[p][t]);
                    if (Math.abs(other[0] - pos[0]) < 0.01f
                            && Math.abs(other[1] - pos[1]) < 0.01f
                            && tokens[p][t] != LudoEngine.BASE) {
                        if (p == player && t == token) index = count;
                        count++;
                    }
                }
            }
            if (count <= 1) return pos;
            float[][] offsets = {{-0.20f, -0.20f}, {0.20f, -0.20f},
                                 {-0.20f, 0.20f}, {0.20f, 0.20f},
                                 {0f, -0.24f}, {0f, 0.24f},
                                 {-0.24f, 0f}, {0.24f, 0f}};
            float[] offset = offsets[Math.min(index, offsets.length - 1)];
            return new float[]{pos[0] + offset[0], pos[1] + offset[1]};
        }

        private void drawToken(Canvas canvas, float x, float y, float radius,
                               int player, boolean glowing) {
            paint.setStyle(Paint.Style.FILL);
            if (glowing) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(
                        System.currentTimeMillis() / 160.0);
                paint.setColor(Color.argb((int) (90 + 90 * pulse),
                        255, 213, 79));
                canvas.drawCircle(x, y, radius * (1.35f + 0.15f * pulse), paint);
            }
            paint.setColor(Color.argb(70, 0, 0, 0));
            canvas.drawOval(new RectF(x - radius * 0.9f, y + radius * 0.55f,
                    x + radius * 0.9f, y + radius * 1.05f), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius, paint);
            paint.setColor(PLAYER_COLORS[player]);
            canvas.drawCircle(x, y, radius * 0.82f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, radius * 0.08f));
            paint.setColor(PLAYER_DARK[player]);
            canvas.drawCircle(x, y, radius * 0.82f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PLAYER_DARK[player]);
            canvas.drawCircle(x, y, radius * 0.38f, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius * 0.20f, paint);
            paint.setColor(Color.argb(150, 255, 255, 255));
            canvas.drawCircle(x - radius * 0.32f, y - radius * 0.38f,
                    radius * 0.22f, paint);
        }

        private void drawDice(Canvas canvas, RectF rect, int value,
                              boolean tappable) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(100, 0, 0, 0));
            canvas.drawRoundRect(new RectF(rect.left, rect.top + dp(5),
                    rect.right, rect.bottom + dp(5)), dp(16), dp(16), paint);
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(tappable ? 3.5f : 1.5f));
            paint.setColor(tappable ? Color.rgb(255, 193, 7)
                    : Color.rgb(170, 170, 190));
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.FILL);

            float cx = rect.centerX();
            float cy = rect.centerY();
            float d = rect.width() * 0.26f;
            float pip = rect.width() * 0.085f;
            float[][] positions;
            switch (value) {
                case 1:
                    positions = new float[][]{{0, 0}};
                    break;
                case 2:
                    positions = new float[][]{{-1, -1}, {1, 1}};
                    break;
                case 3:
                    positions = new float[][]{{-1, -1}, {0, 0}, {1, 1}};
                    break;
                case 4:
                    positions = new float[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
                    break;
                case 5:
                    positions = new float[][]{{-1, -1}, {1, -1}, {0, 0},
                            {-1, 1}, {1, 1}};
                    break;
                default:
                    positions = new float[][]{{-1, -1}, {1, -1}, {-1, 0},
                            {1, 0}, {-1, 1}, {1, 1}};
                    break;
            }
            paint.setColor(value == 1 || value == 4
                    ? Color.rgb(211, 47, 47) : Color.rgb(35, 35, 55));
            for (float[] pos : positions) {
                canvas.drawCircle(cx + pos[0] * d, cy + pos[1] * d, pip, paint);
            }
        }

        private void drawWinnerOverlay(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(170, 8, 8, 28));
            canvas.drawRect(0, 0, w, h, paint);

            float cardW = Math.min(w - dp(56), dp(380));
            float cardH = dp(372);
            RectF card = new RectF(w / 2f - cardW / 2f, h / 2f - cardH / 2f,
                    w / 2f + cardW / 2f, h / 2f + cardH / 2f);
            paint.setColor(THEME_PANEL[themeIndex]);
            canvas.drawRoundRect(card, dp(24), dp(24), paint);

            int winner = currentWinner();
            drawStar(canvas, w / 2f, card.top + dp(60), dp(36),
                    Color.rgb(245, 166, 35));
            drawToken(canvas, w / 2f, card.top + dp(60), dp(20), winner, false);
            drawText(canvas,
                    truncate(nameFor(winner) + " WINS!", cardW - dp(32), 29),
                    w / 2f, card.top + dp(128), 29, PLAYER_DARK[winner],
                    true, Paint.Align.CENTER);
            drawText(canvas, "All 4 tokens reached home", w / 2f,
                    card.top + dp(156), 15, THEME_PANEL_TEXT[themeIndex],
                    false, Paint.Align.CENTER);
            if (rewardAmount > 0) {
                drawText(canvas, "+" + rewardAmount + " coins", w / 2f,
                        card.top + dp(190), 22, Color.rgb(245, 160, 0),
                        true, Paint.Align.CENTER);
                drawText(canvas, "Balance: " + coins + " coins  •  Level "
                                + profileLevel(),
                        w / 2f, card.top + dp(216), 14,
                        THEME_PANEL_TEXT[themeIndex], false,
                        Paint.Align.CENTER);
            }

            float buttonW = cardW - dp(48);
            playAgainRect.set(w / 2f - buttonW / 2f, card.top + dp(238),
                    w / 2f + buttonW / 2f, card.top + dp(238) + dp(52));
            if (gameMode == MODE_ONLINE) {
                boolean isHost = yourSeat == hostSeat;
                drawButton(canvas, playAgainRect,
                        isHost ? "Rematch" : "Waiting for host rematch...",
                        Color.rgb(67, 160, 71), isHost, 17);
            } else {
                drawButton(canvas, playAgainRect, "Play Again",
                        Color.rgb(67, 160, 71), true, 18);
            }
            winnerMenuRect.set(w / 2f - buttonW / 2f, card.top + dp(302),
                    w / 2f + buttonW / 2f, card.top + dp(302) + dp(52));
            drawButton(canvas, winnerMenuRect, "Home",
                    Color.rgb(84, 70, 140), true, 18);
        }

        private String[] pauseLabels() {
            if (gameMode == MODE_ONLINE) {
                return new String[]{"Resume", "Sound: " + (soundOn ? "ON" : "OFF"),
                        "Music: " + (musicOn ? "ON" : "OFF"),
                        "Vibration: " + (vibrationOn ? "ON" : "OFF"),
                        "Resign", "Quit to Home"};
            }
            return new String[]{"Resume", "Restart Game",
                    "Sound: " + (soundOn ? "ON" : "OFF"),
                    "Music: " + (musicOn ? "ON" : "OFF"),
                    "Resign", "Quit to Home"};
        }

        private void drawPauseOverlay(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(175, 8, 8, 28));
            canvas.drawRect(0, 0, w, h, paint);
            float cardW = Math.min(w - dp(64), dp(360));
            String[] labels = pauseLabels();
            float buttonH = dp(52);
            float cardH = dp(92) + labels.length * (buttonH + dp(12)) + dp(14);
            RectF card = new RectF(w / 2f - cardW / 2f, h / 2f - cardH / 2f,
                    w / 2f + cardW / 2f, h / 2f + cardH / 2f);
            paint.setColor(THEME_PANEL[themeIndex]);
            canvas.drawRoundRect(card, dp(24), dp(24), paint);
            drawText(canvas, "Paused", w / 2f, card.top + dp(52), 28,
                    THEME_PANEL_TEXT[themeIndex], true, Paint.Align.CENTER);
            int[] colors = {Color.rgb(67, 160, 71), Color.rgb(30, 136, 229),
                    Color.rgb(94, 53, 177), Color.rgb(94, 53, 177),
                    Color.rgb(230, 120, 0), Color.rgb(160, 40, 60)};
            float top = card.top + dp(78);
            for (int i = 0; i < labels.length; i++) {
                pauseButtons[i].set(card.left + dp(24),
                        top + i * (buttonH + dp(12)), card.right - dp(24),
                        top + i * (buttonH + dp(12)) + buttonH);
                drawButton(canvas, pauseButtons[i], labels[i],
                        colors[Math.min(i, colors.length - 1)], true, 17);
            }
        }

        private void drawChatPanel(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(120, 8, 8, 28));
            canvas.drawRect(0, 0, w, h, paint);
            float panelH = Math.min(h - dp(24), dp(520));
            RectF panel = new RectF(dp(12), h - panelH - dp(12),
                    w - dp(12), h - dp(12));
            paint.setColor(THEME_PANEL[themeIndex]);
            canvas.drawRoundRect(panel, dp(22), dp(22), paint);
            drawText(canvas, "Quick Chat", panel.left + dp(20),
                    panel.top + dp(36), 20, THEME_PANEL_TEXT[themeIndex],
                    true, Paint.Align.LEFT);
            chatCloseRect.set(panel.right - dp(58), panel.top + dp(10),
                    panel.right - dp(12), panel.top + dp(50));
            drawButton(canvas, chatCloseRect, "✕", Color.rgb(160, 40, 60),
                    true, 16);

            List<String> history = gameMode == MODE_ONLINE
                    ? onlineChatHistory : localChatHistory;
            float y = panel.top + dp(66);
            if (history.isEmpty()) {
                drawText(canvas, "No messages yet - say hello!",
                        panel.left + dp(20), y, 14,
                        THEME_PANEL_TEXT[themeIndex], false, Paint.Align.LEFT);
                y += dp(24);
            } else {
                int from = Math.max(0, history.size() - 5);
                for (int i = from; i < history.size(); i++) {
                    drawText(canvas,
                            truncate(history.get(i), panel.width() - dp(40), 14),
                            panel.left + dp(20), y, 14,
                            THEME_PANEL_TEXT[themeIndex], false,
                            Paint.Align.LEFT);
                    y += dp(24);
                }
            }

            float quickTop = panel.top + dp(196);
            float gap = dp(10);
            float btnW = (panel.width() - dp(40) - gap) / 2f;
            float btnH = dp(46);
            for (int i = 0; i < QUICK_MESSAGES.length; i++) {
                float left = panel.left + dp(20) + (i % 2) * (btnW + gap);
                float top = quickTop + (i / 2) * (btnH + gap);
                chatQuickRects[i].set(left, top, left + btnW, top + btnH);
                drawButton(canvas, chatQuickRects[i], QUICK_MESSAGES[i],
                        Color.rgb(94, 53, 177), true, 15);
            }
            float emojiTop = quickTop + 3 * (btnH + gap) + dp(4);
            float emojiW = (panel.width() - dp(40) - gap * 5) / 6f;
            for (int i = 0; i < EMOJIS.length; i++) {
                float left = panel.left + dp(20) + i * (emojiW + gap);
                chatEmojiRects[i].set(left, emojiTop, left + emojiW,
                        emojiTop + dp(52));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(46, 120, 90, 200));
                canvas.drawRoundRect(chatEmojiRects[i], dp(14), dp(14), paint);
                drawText(canvas, EMOJIS[i], chatEmojiRects[i].centerX(),
                        chatEmojiRects[i].centerY() + dp(10), 26,
                        Color.BLACK, false, Paint.Align.CENTER);
            }
        }

        // ----------------------------------------------------------- touch

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_DOWN) return true;
            float x = event.getX();
            float y = event.getY();

            if (chatOpen && (screen == SCREEN_GAME || screen == SCREEN_LOBBY)) {
                if (chatCloseRect.contains(x, y)) {
                    chatOpen = false;
                    view.invalidate();
                    return true;
                }
                for (int i = 0; i < QUICK_MESSAGES.length; i++) {
                    if (chatQuickRects[i].contains(x, y)) {
                        sendChat(QUICK_MESSAGES[i]);
                        return true;
                    }
                }
                for (int i = 0; i < EMOJIS.length; i++) {
                    if (chatEmojiRects[i].contains(x, y)) {
                        sendChat(EMOJIS[i]);
                        return true;
                    }
                }
                return true;
            }

            if (screen == SCREEN_MENU) {
                handleHomeTouch(x, y);
                return true;
            }
            if (screen == SCREEN_SETUP) {
                handleSetupTouch(x, y);
                return true;
            }
            if (screen == SCREEN_SETTINGS) {
                handleSettingsTouch(x, y);
                return true;
            }
            if (screen == SCREEN_HOWTO) {
                if (backRect.contains(x, y)) {
                    clickSound();
                    screen = SCREEN_MENU;
                    view.invalidate();
                }
                return true;
            }
            if (screen == SCREEN_LOBBY) {
                if (yourSeat == hostSeat && startButtonRect.contains(x, y)) {
                    playTone(ToneGenerator.TONE_PROP_ACK, 120);
                    startOnlineGame();
                } else if (chatButtonRect.contains(x, y)) {
                    clickSound();
                    chatOpen = true;
                    view.invalidate();
                } else if (leaveButtonRect.contains(x, y)) {
                    clickSound();
                    goToMenu();
                }
                return true;
            }

            // Game screen
            if (currentWinner() != -1) {
                if (playAgainRect.contains(x, y)) {
                    clickSound();
                    if (gameMode == MODE_ONLINE) {
                        if (yourSeat == hostSeat) rematchOnline();
                    } else {
                        restartLocalGame();
                    }
                } else if (winnerMenuRect.contains(x, y)) {
                    clickSound();
                    goToMenu();
                }
                return true;
            }
            if (paused) {
                handlePauseTouch(x, y);
                return true;
            }
            if (pauseButtonRect.contains(x, y)) {
                clickSound();
                paused = true;
                view.invalidate();
                return true;
            }
            if (chatButtonRect.contains(x, y)) {
                clickSound();
                chatOpen = true;
                view.invalidate();
                return true;
            }
            if (diceRect.contains(x, y) && canHumanRoll()) {
                if (gameMode == MODE_ONLINE) onlineRoll();
                else humanRollLocal();
                return true;
            }
            int seat = gameMode == MODE_ONLINE ? yourSeat : engine.turn;
            if (seat >= 0) {
                int bestToken = -1;
                float bestDistance = Float.MAX_VALUE;
                for (int t = 0; t < 4; t++) {
                    if (!isMovable(seat, t)) continue;
                    float dx = x - tokenCenters[seat][t][0];
                    float dy = y - tokenCenters[seat][t][1];
                    float distance = dx * dx + dy * dy;
                    float reach = Math.max(tokenRadius * 1.8f, dp(30));
                    if (distance < reach * reach && distance < bestDistance) {
                        bestDistance = distance;
                        bestToken = t;
                    }
                }
                if (bestToken >= 0) {
                    if (gameMode == MODE_ONLINE) onlineMove(bestToken);
                    else animateLocalMove(bestToken);
                }
            }
            return true;
        }

        private void handleHomeTouch(float x, float y) {
            if (profileRect.contains(x, y)) {
                clickSound();
                settingsReturnScreen = SCREEN_MENU;
                screen = SCREEN_SETTINGS;
                view.invalidate();
                return;
            }
            if (coinsRect.contains(x, y)) {
                toast("Win games to earn coins: +200 offline, +500 online");
                return;
            }
            if (gemsRect.contains(x, y)) {
                toast("Gems: " + gems + " - special rewards coming soon");
                return;
            }
            for (int i = 0; i < 4; i++) {
                if (!modeCards[i].contains(x, y)) continue;
                clickSound();
                if (i == 0) {
                    openSetup(MODE_COMPUTER);
                } else if (i == 1) {
                    openSetup(MODE_LOCAL);
                } else if (i == 2) {
                    quickJoin();
                } else {
                    createRoom(true);
                }
                return;
            }
            if (homeButtons[0].contains(x, y)) {
                clickSound();
                showJoinDialog();
            } else if (homeButtons[1].contains(x, y)) {
                clickSound();
                screen = SCREEN_HOWTO;
                view.invalidate();
            } else if (homeButtons[2].contains(x, y)) {
                clickSound();
                settingsReturnScreen = SCREEN_MENU;
                screen = SCREEN_SETTINGS;
                view.invalidate();
            }
        }

        private void handleSetupTouch(float x, float y) {
            for (int i = 0; i < 3; i++) {
                if (countRects[i].contains(x, y)) {
                    clickSound();
                    setupCount = i + 2;
                    view.invalidate();
                    return;
                }
            }
            boolean[] active = setupActiveSeats();
            for (int seat = 0; seat < 4; seat++) {
                if (!active[seat] || setupRowRects[seat].isEmpty()) continue;
                if (!setupRowRects[seat].contains(x, y)) continue;
                clickSound();
                if (setupMode == MODE_COMPUTER) {
                    setupHumanSeat = seat;
                } else if (setupToggleRects[seat].contains(x, y)) {
                    if (!localSeatAi[seat]) {
                        // Switching a human to AI: keep at least one human.
                        int humans = 0;
                        for (int s = 0; s < 4; s++) {
                            if (active[s] && !localSeatAi[s]) humans++;
                        }
                        if (humans <= 1) {
                            toast("At least one human player is needed");
                            return;
                        }
                    }
                    localSeatAi[seat] = !localSeatAi[seat];
                } else if (!localSeatAi[seat] && seat != 0) {
                    showEditLocalNameDialog(seat);
                    return;
                }
                view.invalidate();
                return;
            }
            if (startSetupRect.contains(x, y)) {
                playTone(ToneGenerator.TONE_PROP_ACK, 140);
                startSetupGame();
            } else if (backRect.contains(x, y)) {
                clickSound();
                screen = SCREEN_MENU;
                view.invalidate();
            }
        }

        private void handleSettingsTouch(float x, float y) {
            for (int i = 0; i < themeRects.length; i++) {
                if (themeRects[i].contains(x, y)) {
                    clickSound();
                    themeIndex = i;
                    savePrefs();
                    view.invalidate();
                    return;
                }
            }
            for (int i = 0; i < settingsRows.length; i++) {
                if (!settingsRows[i].contains(x, y)) continue;
                clickSound();
                if (i == 0) {
                    showEditNameDialog();
                } else if (i == 1) {
                    showEditServerDialog();
                } else if (i == 2) {
                    soundOn = !soundOn;
                    savePrefs();
                    if (soundOn) clickSound();
                } else if (i == 3) {
                    musicOn = !musicOn;
                    savePrefs();
                    updateMusic();
                } else if (i == 4) {
                    vibrationOn = !vibrationOn;
                    savePrefs();
                    if (vibrationOn) vibrate(50);
                }
                view.invalidate();
                return;
            }
            if (backRect.contains(x, y)) {
                clickSound();
                screen = settingsReturnScreen;
                updateMusic();
                view.invalidate();
            }
        }

        private void handlePauseTouch(float x, float y) {
            String[] labels = pauseLabels();
            for (int i = 0; i < labels.length; i++) {
                if (!pauseButtons[i].contains(x, y)) continue;
                clickSound();
                if (i == 0) {
                    paused = false;
                    resetTurnTimer();
                } else if (gameMode != MODE_ONLINE && i == 1) {
                    paused = false;
                    restartLocalGame();
                    return;
                } else if (labels[i].startsWith("Sound:")) {
                    soundOn = !soundOn;
                    savePrefs();
                } else if (labels[i].startsWith("Music:")) {
                    musicOn = !musicOn;
                    savePrefs();
                } else if (labels[i].startsWith("Vibration:")) {
                    vibrationOn = !vibrationOn;
                    savePrefs();
                    if (vibrationOn) vibrate(50);
                } else if (labels[i].equals("Resign")) {
                    showResignConfirm();
                    return;
                } else if (labels[i].equals("Quit to Home")) {
                    goToMenu();
                    return;
                }
                view.invalidate();
                return;
            }
        }
    }
}
