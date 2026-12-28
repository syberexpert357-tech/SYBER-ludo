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
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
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
 * SYBER Ludo - offline vs AI and online multiplayer client.
 * All drawing is done on a Canvas; game rules live in LudoEngine
 * (offline) and on the authoritative Python server (online).
 */
public class MainActivity extends Activity {

    private static final int SCREEN_MENU = 0;
    private static final int SCREEN_LOBBY = 1;
    private static final int SCREEN_GAME = 2;

    private static final String PREFS = "syber_ludo";
    private static final String DEFAULT_SERVER = "https://your-ludo-server.example.com";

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

    private GameView view;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private ToneGenerator tones;

    private int screen = SCREEN_MENU;
    private boolean onlineMode = false;
    private String message = "";

    // Offline state
    private final LudoEngine engine = new LudoEngine();
    private final String[] offlineNames = {"You", "Computer Green",
            "Computer Yellow", "Computer Blue"};

    // Online state
    private String playerName = "SYBER";
    private String serverUrl = DEFAULT_SERVER;
    private String roomCode = "";
    private String playerId = "";
    private int yourSeat = -1;
    private int hostSeat = 0;
    private boolean onlineStarted = false;
    private final int[][] onlineTokens = new int[4][4];
    private final String[] onlineNames = {"Red", "Green", "Yellow", "Blue"};
    private final String[] onlineTypes = {"empty", "empty", "empty", "empty"};
    private int onlineTurn = 0;
    private int onlineDice = 0;
    private String onlinePhase = "lobby";
    private final boolean[] onlineMovable = new boolean[4];
    private int onlineWinner = -1;
    private int onlineVersion = -1;
    private volatile boolean polling = false;
    private boolean requestInFlight = false;
    private int sessionGeneration = 0;

    // Animation state
    private boolean animatingToken = false;
    private int animPlayer = -1;
    private int animToken = -1;
    private final List<float[]> animPath = new ArrayList<>();
    private long animStartMs = 0;
    private static final long ANIM_STEP_MS = 210;
    private long diceRollingUntil = 0;
    private int displayDice = 6;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        playerName = prefs.getString("playerName", "SYBER");
        serverUrl = prefs.getString("serverUrl", DEFAULT_SERVER);
        for (int p = 0; p < 4; p++) {
            for (int t = 0; t < 4; t++) onlineTokens[p][t] = LudoEngine.BASE;
        }
        try {
            tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 65);
        } catch (RuntimeException ignored) {
            tones = null;
        }
        view = new GameView(this);
        setContentView(view);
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
        if (screen != SCREEN_MENU) {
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
        screen = SCREEN_MENU;
        view.invalidate();
    }

    private void playTone(int tone, int durationMs) {
        if (tones != null) {
            try {
                tones.startTone(tone, durationMs);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------ offline

    private void startOfflineGame() {
        onlineMode = false;
        engine.reset();
        message = "Your turn - tap the dice";
        screen = SCREEN_GAME;
        view.invalidate();
    }

    private boolean isHumanOfflineTurn() {
        return !onlineMode && engine.turn == 0 && engine.winner == -1;
    }

    private void humanRollOffline() {
        if (!isHumanOfflineTurn() || engine.phase != LudoEngine.PHASE_ROLL
                || animatingToken) {
            return;
        }
        int value = engine.rollDice();
        animateDice(value, new Runnable() {
            @Override
            public void run() {
                afterOfflineRoll();
            }
        });
    }

    private void afterOfflineRoll() {
        message = engine.lastMessage;
        view.invalidate();
        if (engine.phase == LudoEngine.PHASE_PASS) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    engine.passTurn();
                    message = turnMessage();
                    view.invalidate();
                    maybeScheduleAi();
                }
            }, 1000);
        } else if (engine.phase == LudoEngine.PHASE_MOVE
                && engine.turn != 0) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    aiMoveOffline();
                }
            }, 550);
        }
    }

    private String turnMessage() {
        if (engine.winner != -1) {
            return LudoEngine.PLAYER_NAMES[engine.winner] + " wins!";
        }
        if (engine.turn == 0) return "Your turn - tap the dice";
        return offlineNames[engine.turn] + " is thinking...";
    }

    private void maybeScheduleAi() {
        if (onlineMode || engine.winner != -1 || engine.turn == 0) return;
        if (engine.phase != LudoEngine.PHASE_ROLL) return;
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (onlineMode || screen != SCREEN_GAME) return;
                if (engine.turn == 0 || engine.phase != LudoEngine.PHASE_ROLL) return;
                int value = engine.rollDice();
                animateDice(value, new Runnable() {
                    @Override
                    public void run() {
                        afterOfflineRoll();
                    }
                });
            }
        }, 850);
    }

    private void aiMoveOffline() {
        if (onlineMode || engine.winner != -1) return;
        int token = engine.chooseAiMove(engine.turn, engine.dice);
        if (token < 0) {
            engine.phase = LudoEngine.PHASE_PASS;
            afterOfflineRoll();
            return;
        }
        animateOfflineMove(token);
    }

    private void animateOfflineMove(final int token) {
        final int player = engine.turn;
        int from = engine.tokens[player][token];
        int to = (from == LudoEngine.BASE) ? 0 : from + engine.dice;
        startTokenAnimation(player, token, from, to, new Runnable() {
            @Override
            public void run() {
                LudoEngine.MoveResult result = engine.applyMove(token);
                if (result != null) {
                    if (result.capturedCount > 0) {
                        playTone(ToneGenerator.TONE_PROP_NACK, 220);
                    } else if (result.finishedToken) {
                        playTone(ToneGenerator.TONE_PROP_ACK, 220);
                    } else {
                        playTone(ToneGenerator.TONE_PROP_BEEP, 90);
                    }
                    message = result.won ? turnMessage()
                            : (engine.turn == 0 && engine.phase == LudoEngine.PHASE_ROLL
                                    ? "Your turn - tap the dice"
                                    : engine.lastMessage);
                }
                view.invalidate();
                maybeScheduleAi();
            }
        });
    }

    private void animateDice(final int finalValue, final Runnable done) {
        playTone(ToneGenerator.TONE_PROP_BEEP, 120);
        diceRollingUntil = System.currentTimeMillis() + 480;
        view.invalidate();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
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
        // Small hop arc while stepping between cells.
        float hop = (float) Math.sin(fraction * Math.PI) * 0.16f;
        return new float[]{a[0] + (b[0] - a[0]) * fraction,
                           a[1] + (b[1] - a[1]) * fraction - hop};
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

    private void createRoom() {
        if (requestInFlight) return;
        requestInFlight = true;
        final int generation = sessionGeneration;
        message = "Creating room...";
        view.invalidate();
        try {
            JSONObject body = new JSONObject();
            body.put("name", playerName);
            httpJson("POST", "/rooms", body, new JsonCallback() {
                @Override
                public void onOk(JSONObject json) {
                    requestInFlight = false;
                    if (generation != sessionGeneration) return;
                    roomCode = json.optString("code");
                    playerId = json.optString("playerId");
                    yourSeat = json.optInt("seat", 0);
                    onlineMode = true;
                    onlineVersion = -1;
                    applyOnlineState(json.optJSONObject("state"));
                    screen = SCREEN_LOBBY;
                    message = "Share the room code with friends";
                    startPolling();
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
            toast("Could not create room");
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
                    roomCode = json.optString("code", code);
                    playerId = json.optString("playerId");
                    yourSeat = json.optInt("seat", -1);
                    onlineMode = true;
                    onlineVersion = -1;
                    applyOnlineState(json.optJSONObject("state"));
                    screen = SCREEN_LOBBY;
                    message = "Waiting for the host to start";
                    startPolling();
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
            toast("Could not join room");
        }
    }

    private void startOnlineGame() {
        if (requestInFlight) return;
        requestInFlight = true;
        try {
            JSONObject body = new JSONObject();
            body.put("playerId", playerId);
            httpJson("POST", "/rooms/" + roomCode + "/start", body,
                    new JsonCallback() {
                        @Override
                        public void onOk(JSONObject json) {
                            requestInFlight = false;
                            applyOnlineState(json.optJSONObject("state"));
                            screen = SCREEN_GAME;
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

    private void onlineRoll() {
        if (requestInFlight || animatingToken) return;
        if (onlineTurn != yourSeat || !"roll".equals(onlinePhase)) return;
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
        if (requestInFlight || animatingToken) return;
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
                                    if (onlineStarted && screen == SCREEN_LOBBY) {
                                        screen = SCREEN_GAME;
                                    }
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

        int[][] oldTokens = new int[4][4];
        for (int p = 0; p < 4; p++) {
            System.arraycopy(onlineTokens[p], 0, oldTokens[p], 0, 4);
        }
        boolean wasStarted = onlineStarted;

        roomCode = state.optString("code", roomCode);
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
        if (onlineWinner != -1) {
            message = onlineNames[onlineWinner] + " wins!";
        } else if (onlineStarted && onlineTurn == yourSeat
                && "roll".equals(onlinePhase)) {
            message = "Your turn - tap the dice";
        } else if (onlineStarted && onlineTurn == yourSeat
                && "move".equals(onlinePhase)) {
            message = "You rolled " + onlineDice + " - tap a glowing token";
        }

        // Animate a single token that advanced since the last state.
        if (changed && wasStarted && onlineStarted && !animatingToken
                && screen == SCREEN_GAME) {
            outer:
            for (int p = 0; p < 4; p++) {
                for (int t = 0; t < 4; t++) {
                    int from = oldTokens[p][t];
                    int to = onlineTokens[p][t];
                    if ((from == LudoEngine.BASE && to == 0)
                            || (from >= 0 && to > from && to - from <= 6)) {
                        startTokenAnimation(p, t, from, to, null);
                        break outer;
                    }
                }
            }
        }
        onlineVersion = version;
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

    private void showSettingsDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, 0);

        final EditText nameInput = new EditText(this);
        nameInput.setHint("Your name");
        nameInput.setText(playerName);
        nameInput.setSingleLine(true);
        layout.addView(nameInput);

        final EditText serverInput = new EditText(this);
        serverInput.setHint("Server URL, e.g. http://1.2.3.4:8765");
        serverInput.setText(serverUrl);
        serverInput.setSingleLine(true);
        serverInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        layout.addView(serverInput);

        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setMessage("Name and the address of your Ludo server. "
                        + "The server code is in the server/ folder of the project.")
                .setView(layout)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        playerName = nameInput.getText().toString().trim();
                        if (playerName.isEmpty()) playerName = "SYBER";
                        serverUrl = serverInput.getText().toString().trim();
                        if (serverUrl.isEmpty()) serverUrl = DEFAULT_SERVER;
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString("playerName", playerName)
                                .putString("serverUrl", serverUrl)
                                .apply();
                        toast("Settings saved");
                        view.invalidate();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showHowToPlay() {
        new AlertDialog.Builder(this)
                .setTitle("How to Play")
                .setMessage("Roll a 6 to bring a token out of base.\n\n"
                        + "Move all 4 tokens around the board and into the centre "
                        + "to win. An exact roll is needed to finish a token.\n\n"
                        + "Landing on an opponent sends their token back to base, "
                        + "except on star (safe) cells.\n\n"
                        + "Rolling a 6, capturing, or finishing a token gives an "
                        + "extra turn. Three sixes in a row loses the turn.\n\n"
                        + "Offline: you are Red against 3 computer players.\n"
                        + "Online: create a room, share the code, and start when "
                        + "friends join. Empty seats are played by the computer.")
                .setPositiveButton("OK", null)
                .show();
    }

    // -------------------------------------------------------------- drawing

    private class GameView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF[] menuButtons = new RectF[5];
        private final RectF diceRect = new RectF();
        private final RectF menuButtonRect = new RectF();
        private final RectF startButtonRect = new RectF();
        private final RectF leaveButtonRect = new RectF();
        private final RectF playAgainRect = new RectF();
        private final RectF winnerMenuRect = new RectF();
        private final float[][][] tokenCenters = new float[4][4][2];
        private float tokenRadius = 10f;
        private float boardLeft;
        private float boardTop;
        private float cell;

        GameView(Context context) {
            super(context);
            for (int i = 0; i < menuButtons.length; i++) menuButtons[i] = new RectF();
        }

        private float dp(float value) {
            return value * getResources().getDisplayMetrics().density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            drawBackground(canvas);
            if (screen == SCREEN_MENU) {
                drawMenu(canvas);
            } else if (screen == SCREEN_LOBBY) {
                drawLobby(canvas);
            } else {
                drawGame(canvas);
            }
            // Keep pulse / dice animations smooth without a game loop thread.
            postInvalidateDelayed(50);
        }

        private void drawBackground(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    Color.rgb(18, 18, 48), Color.rgb(52, 24, 84),
                    Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            // Soft decorative circles in the four player colours.
            int[] alphas = {36, 30, 30, 36};
            float[][] spots = {{0.08f, 0.10f}, {0.94f, 0.16f},
                               {0.90f, 0.88f}, {0.06f, 0.82f}};
            for (int i = 0; i < 4; i++) {
                paint.setColor(PLAYER_COLORS[i]);
                paint.setAlpha(alphas[i]);
                canvas.drawCircle(w * spots[i][0], h * spots[i][1], dp(70), paint);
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

        private void drawButton(Canvas canvas, RectF rect, String label,
                                int color, boolean enabled) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(90, 0, 0, 0));
            RectF shadow = new RectF(rect.left, rect.top + dp(4),
                    rect.right, rect.bottom + dp(4));
            canvas.drawRoundRect(shadow, dp(16), dp(16), paint);
            paint.setColor(enabled ? color : Color.rgb(90, 90, 110));
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(Color.argb(120, 255, 255, 255));
            canvas.drawRoundRect(rect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.FILL);
            float textY = rect.centerY() + dp(7);
            drawText(canvas, label, rect.centerX(), textY, 19,
                    Color.WHITE, true, Paint.Align.CENTER);
        }

        private void drawMenu(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;

            // Four glossy tokens as a logo motif.
            float logoY = h * 0.13f;
            float r = dp(26);
            float gap = dp(64);
            for (int i = 0; i < 4; i++) {
                drawToken(canvas, cx + (i - 1.5f) * gap, logoY, r, i, false);
            }
            drawText(canvas, "SYBER LUDO", cx, h * 0.13f + dp(78), 42,
                    Color.WHITE, true, Paint.Align.CENTER);
            drawText(canvas, "Offline AI  •  Online Rooms", cx,
                    h * 0.13f + dp(108), 16, Color.rgb(200, 200, 230),
                    false, Paint.Align.CENTER);
            drawText(canvas, "Playing as " + playerName, cx,
                    h * 0.13f + dp(134), 14, Color.rgb(160, 160, 200),
                    false, Paint.Align.CENTER);

            String[] labels = {"Play Offline vs AI", "Create Online Room",
                    "Join Online Room", "Settings (Name / Server)", "How to Play"};
            int[] colors = {Color.rgb(229, 57, 53), Color.rgb(67, 160, 71),
                    Color.rgb(30, 136, 229), Color.rgb(94, 53, 177),
                    Color.rgb(84, 84, 110)};
            float buttonW = Math.min(w - dp(56), dp(380));
            float buttonH = dp(58);
            float top = h * 0.385f;
            for (int i = 0; i < labels.length; i++) {
                menuButtons[i].set(cx - buttonW / 2f,
                        top + i * (buttonH + dp(16)),
                        cx + buttonW / 2f,
                        top + i * (buttonH + dp(16)) + buttonH);
                drawButton(canvas, menuButtons[i], labels[i], colors[i], true);
            }
            drawText(canvas, "Server: " + normalizedServerUrl(), cx,
                    h - dp(28), 12, Color.rgb(150, 150, 190),
                    false, Paint.Align.CENTER);
        }

        private void drawLobby(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float cx = w / 2f;
            drawText(canvas, "Online Room", cx, dp(64), 30, Color.WHITE,
                    true, Paint.Align.CENTER);
            drawText(canvas, "Room Code", cx, dp(104), 15,
                    Color.rgb(190, 190, 225), false, Paint.Align.CENTER);
            drawText(canvas, roomCode, cx, dp(158), 48,
                    Color.rgb(255, 213, 79), true, Paint.Align.CENTER);
            drawText(canvas, "Share this code with your friends", cx, dp(188),
                    14, Color.rgb(170, 170, 205), false, Paint.Align.CENTER);

            float rowW = Math.min(w - dp(48), dp(400));
            float rowH = dp(52);
            float top = dp(212);
            for (int seat = 0; seat < 4; seat++) {
                RectF row = new RectF(cx - rowW / 2f, top + seat * (rowH + dp(12)),
                        cx + rowW / 2f, top + seat * (rowH + dp(12)) + rowH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(210, 255, 255, 255));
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
                drawText(canvas, label, row.left + dp(66),
                        row.centerY() + dp(6), 17, Color.rgb(35, 35, 60),
                        true, Paint.Align.LEFT);
                drawText(canvas, LudoEngine.PLAYER_NAMES[seat],
                        row.right - dp(16), row.centerY() + dp(6), 14,
                        PLAYER_DARK[seat], true, Paint.Align.RIGHT);
            }

            float buttonW = Math.min(w - dp(56), dp(380));
            float buttonTop = top + 4 * (rowH + dp(12)) + dp(18);
            startButtonRect.set(cx - buttonW / 2f, buttonTop,
                    cx + buttonW / 2f, buttonTop + dp(58));
            if (yourSeat == hostSeat) {
                drawButton(canvas, startButtonRect, "Start Game",
                        Color.rgb(67, 160, 71), true);
                drawText(canvas, "Empty seats will be played by the computer",
                        cx, buttonTop + dp(84), 13,
                        Color.rgb(170, 170, 205), false, Paint.Align.CENTER);
            } else {
                drawText(canvas, "Waiting for the host to start...", cx,
                        buttonTop + dp(34), 16, Color.rgb(210, 210, 240),
                        true, Paint.Align.CENTER);
            }
            leaveButtonRect.set(cx - buttonW / 2f, h - dp(96),
                    cx + buttonW / 2f, h - dp(38));
            drawButton(canvas, leaveButtonRect, "Leave Room",
                    Color.rgb(120, 40, 60), true);
        }

        // ---------------------------------------------------------- game

        private int[][] currentTokens() {
            return onlineMode ? onlineTokens : engine.tokens;
        }

        private int currentTurn() {
            return onlineMode ? onlineTurn : engine.turn;
        }

        private int currentDice() {
            if (System.currentTimeMillis() < diceRollingUntil) {
                return random.nextInt(6) + 1;
            }
            int value = onlineMode ? onlineDice : engine.dice;
            return value >= 1 && value <= 6 ? value : displayDice;
        }

        private boolean canHumanRoll() {
            if (animatingToken || currentWinner() != -1) return false;
            if (onlineMode) {
                return onlineStarted && onlineTurn == yourSeat
                        && "roll".equals(onlinePhase);
            }
            return isHumanOfflineTurn() && engine.phase == LudoEngine.PHASE_ROLL;
        }

        private boolean isMovable(int player, int token) {
            if (animatingToken) return false;
            if (onlineMode) {
                return onlineTurn == yourSeat && player == yourSeat
                        && "move".equals(onlinePhase) && onlineMovable[token];
            }
            return engine.turn == 0 && player == 0
                    && engine.phase == LudoEngine.PHASE_MOVE
                    && LudoEngine.canMoveToken(engine.tokens, 0, token, engine.dice);
        }

        private int currentWinner() {
            return onlineMode ? onlineWinner : engine.winner;
        }

        private String nameFor(int seat) {
            return onlineMode ? onlineNames[seat] : offlineNames[seat];
        }

        private void drawGame(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float boardSize = Math.min(w - dp(16), h - dp(318));
            boardLeft = (w - boardSize) / 2f;
            boardTop = dp(92);
            cell = boardSize / 15f;
            tokenRadius = cell * 0.40f;

            drawText(canvas, onlineMode ? "SYBER LUDO  •  Room " + roomCode
                            : "SYBER LUDO",
                    dp(16), dp(36), 19, Color.WHITE, true, Paint.Align.LEFT);
            menuButtonRect.set(w - dp(92), dp(14), w - dp(14), dp(50));
            drawButton(canvas, menuButtonRect, "Menu",
                    Color.rgb(84, 84, 110), true);

            drawPlayerChip(canvas, 0, boardLeft, dp(58), boardSize / 2f - dp(4));
            drawPlayerChip(canvas, 1, boardLeft + boardSize / 2f + dp(4),
                    dp(58), boardSize / 2f - dp(4));

            drawBoard(canvas);

            float belowBoard = boardTop + boardSize + dp(10);
            drawPlayerChip(canvas, 3, boardLeft, belowBoard, boardSize / 2f - dp(4));
            drawPlayerChip(canvas, 2, boardLeft + boardSize / 2f + dp(4),
                    belowBoard, boardSize / 2f - dp(4));

            float controlsTop = belowBoard + dp(52);
            float diceSize = dp(76);
            diceRect.set(w / 2f - diceSize / 2f, controlsTop,
                    w / 2f + diceSize / 2f, controlsTop + diceSize);
            drawDice(canvas, diceRect, currentDice(), canHumanRoll());
            if (canHumanRoll()) {
                drawText(canvas, "TAP DICE", w / 2f, controlsTop + diceSize + dp(20),
                        13, Color.rgb(255, 213, 79), true, Paint.Align.CENTER);
            }
            drawText(canvas, message == null ? "" : message, w / 2f,
                    controlsTop + diceSize + dp(46), 16,
                    Color.rgb(225, 225, 245), true, Paint.Align.CENTER);

            if (currentWinner() != -1) {
                drawWinnerOverlay(canvas);
            }
        }

        private void drawPlayerChip(Canvas canvas, int seat, float left,
                                    float top, float width) {
            RectF chip = new RectF(left, top, left + width, top + dp(30));
            boolean active = currentTurn() == seat && currentWinner() == -1;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active ? Color.WHITE : Color.argb(70, 255, 255, 255));
            canvas.drawRoundRect(chip, dp(15), dp(15), paint);
            if (active) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.5f));
                paint.setColor(PLAYER_COLORS[seat]);
                canvas.drawRoundRect(chip, dp(15), dp(15), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(PLAYER_COLORS[seat]);
            canvas.drawCircle(chip.left + dp(17), chip.centerY(), dp(9), paint);
            int finished = 0;
            for (int t = 0; t < 4; t++) {
                if (currentTokens()[seat][t] == LudoEngine.FINISHED) finished++;
            }
            String label = truncate(nameFor(seat), width - dp(76), 14)
                    + "  ★" + finished + "/4";
            drawText(canvas, label, chip.left + dp(32), chip.centerY() + dp(5),
                    14, active ? Color.rgb(30, 30, 55) : Color.WHITE,
                    true, Paint.Align.LEFT);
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
            // Shadow + white board
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(110, 0, 0, 0));
            RectF shadow = new RectF(board.left, board.top + dp(6),
                    board.right, board.bottom + dp(6));
            canvas.drawRoundRect(shadow, dp(14), dp(14), paint);
            paint.setColor(Color.rgb(252, 250, 244));
            canvas.drawRoundRect(board, dp(14), dp(14), paint);

            drawBaseQuadrant(canvas, 0, 0, 0);
            drawBaseQuadrant(canvas, 1, 9, 0);
            drawBaseQuadrant(canvas, 2, 9, 9);
            drawBaseQuadrant(canvas, 3, 0, 9);

            // Main track cells
            for (int i = 0; i < 52; i++) {
                int[] c = LudoEngine.TRACK[i];
                int fill = Color.WHITE;
                for (int p = 0; p < 4; p++) {
                    if (LudoEngine.START_OFFSET[p] == i) fill = PLAYER_COLORS[p];
                }
                drawCell(canvas, c[0], c[1], fill);
                if (LudoEngine.isSafeCell(i)) {
                    boolean isStart = i == 0 || i == 13 || i == 26 || i == 39;
                    drawStar(canvas, cellX(c[0] + 0.5f), cellY(c[1] + 0.5f),
                            cell * 0.30f,
                            isStart ? Color.WHITE : Color.rgb(120, 120, 140));
                }
            }
            // Home columns
            for (int p = 0; p < 4; p++) {
                for (int i = 0; i < 5; i++) {
                    int[] c = LudoEngine.HOME_COLUMNS[p][i];
                    drawCell(canvas, c[0], c[1], PLAYER_COLORS[p]);
                }
            }
            drawCentre(canvas);

            // Board border
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setColor(Color.rgb(60, 60, 85));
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
            paint.setColor(Color.rgb(150, 150, 165));
            canvas.drawRect(rect, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawBaseQuadrant(Canvas canvas, int player,
                                      int col, int row) {
            RectF outer = new RectF(cellX(col), cellY(row),
                    cellX(col + 6), cellY(row + 6));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PLAYER_COLORS[player]);
            canvas.drawRect(outer, paint);
            RectF inner = new RectF(cellX(col + 1), cellY(row + 1),
                    cellX(col + 5), cellY(row + 5));
            paint.setColor(Color.WHITE);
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
            // Four triangles pointing at the centre, one per player.
            float[][][] triangles = {
                    {{left, top}, {left, bottom}, {cx, cy}},      // Red (left)
                    {{left, top}, {right, top}, {cx, cy}},        // Green (top)
                    {{right, top}, {right, bottom}, {cx, cy}},    // Yellow (right)
                    {{left, bottom}, {right, bottom}, {cx, cy}}   // Blue (bottom)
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
                paint.setColor(Color.rgb(150, 150, 165));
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
            // Count tokens sharing a cell so they can be fanned out.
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
                    float x = cellX(pos[0]);
                    float y = cellY(pos[1]);
                    tokenCenters[p][t][0] = x;
                    tokenCenters[p][t][1] = y;
                }
            }
            // Draw non-movable first, movable (glowing) on top.
            for (int pass = 0; pass < 2; pass++) {
                for (int p = 0; p < 4; p++) {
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
            // Shadow
            paint.setColor(Color.argb(70, 0, 0, 0));
            canvas.drawOval(new RectF(x - radius * 0.9f, y + radius * 0.55f,
                    x + radius * 0.9f, y + radius * 1.05f), paint);
            // White ring
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, radius, paint);
            // Coloured body
            paint.setColor(PLAYER_COLORS[player]);
            canvas.drawCircle(x, y, radius * 0.82f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, radius * 0.08f));
            paint.setColor(PLAYER_DARK[player]);
            canvas.drawCircle(x, y, radius * 0.82f, paint);
            paint.setStyle(Paint.Style.FILL);
            // Inner disc + gloss highlight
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
            RectF shadow = new RectF(rect.left, rect.top + dp(5),
                    rect.right, rect.bottom + dp(5));
            canvas.drawRoundRect(shadow, dp(16), dp(16), paint);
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
            float cardH = dp(330);
            RectF card = new RectF(w / 2f - cardW / 2f, h / 2f - cardH / 2f,
                    w / 2f + cardW / 2f, h / 2f + cardH / 2f);
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(card, dp(24), dp(24), paint);

            int winner = currentWinner();
            drawStar(canvas, w / 2f, card.top + dp(62), dp(34),
                    Color.rgb(245, 166, 35));
            drawToken(canvas, w / 2f, card.top + dp(62), dp(20), winner, false);
            drawText(canvas, nameFor(winner) + " WINS!", w / 2f,
                    card.top + dp(132), 30, PLAYER_DARK[winner], true,
                    Paint.Align.CENTER);
            drawText(canvas, "All 4 tokens reached home", w / 2f,
                    card.top + dp(162), 15, Color.rgb(90, 90, 115),
                    false, Paint.Align.CENTER);

            float buttonW = cardW - dp(48);
            playAgainRect.set(w / 2f - buttonW / 2f, card.top + dp(188),
                    w / 2f + buttonW / 2f, card.top + dp(188) + dp(52));
            drawButton(canvas, playAgainRect,
                    onlineMode ? "Back to Menu" : "Play Again",
                    Color.rgb(67, 160, 71), true);
            winnerMenuRect.set(w / 2f - buttonW / 2f, card.top + dp(252),
                    w / 2f + buttonW / 2f, card.top + dp(252) + dp(52));
            // Keep the second button inside the card on short screens.
            if (winnerMenuRect.bottom > card.bottom - dp(10)) {
                winnerMenuRect.offset(0, card.bottom - dp(10) - winnerMenuRect.bottom);
            }
            drawButton(canvas, winnerMenuRect, "Main Menu",
                    Color.rgb(84, 84, 110), true);
        }

        // ----------------------------------------------------------- touch

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_DOWN) return true;
            float x = event.getX();
            float y = event.getY();

            if (screen == SCREEN_MENU) {
                if (menuButtons[0].contains(x, y)) {
                    playTone(ToneGenerator.TONE_PROP_BEEP, 80);
                    startOfflineGame();
                } else if (menuButtons[1].contains(x, y)) {
                    playTone(ToneGenerator.TONE_PROP_BEEP, 80);
                    createRoom();
                } else if (menuButtons[2].contains(x, y)) {
                    showJoinDialog();
                } else if (menuButtons[3].contains(x, y)) {
                    showSettingsDialog();
                } else if (menuButtons[4].contains(x, y)) {
                    showHowToPlay();
                }
                return true;
            }

            if (screen == SCREEN_LOBBY) {
                if (yourSeat == hostSeat && startButtonRect.contains(x, y)) {
                    playTone(ToneGenerator.TONE_PROP_ACK, 120);
                    startOnlineGame();
                } else if (leaveButtonRect.contains(x, y)) {
                    goToMenu();
                }
                return true;
            }

            // Game screen
            if (currentWinner() != -1) {
                if (playAgainRect.contains(x, y)) {
                    if (onlineMode) {
                        goToMenu();
                    } else {
                        startOfflineGame();
                    }
                } else if (winnerMenuRect.contains(x, y)) {
                    goToMenu();
                }
                return true;
            }
            if (menuButtonRect.contains(x, y)) {
                goToMenu();
                return true;
            }
            if (diceRect.contains(x, y) && canHumanRoll()) {
                if (onlineMode) onlineRoll();
                else humanRollOffline();
                return true;
            }
            // Token tap: nearest movable token within reach.
            int bestToken = -1;
            float bestDistance = Float.MAX_VALUE;
            int seat = onlineMode ? yourSeat : 0;
            if (seat >= 0) {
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
            }
            if (bestToken >= 0) {
                if (onlineMode) onlineMove(bestToken);
                else animateOfflineMove(bestToken);
            }
            return true;
        }
    }
}
