package com.syber.ludo;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pure-Java Ludo game engine. No Android imports, so the rules can be
 * unit tested on any JVM. The Python game server implements exactly the
 * same rules; keep the two in sync.
 *
 * Players: 0=Red, 1=Green, 2=Yellow, 3=Blue. Four tokens each.
 * Token progress: -1 = base, 0 = start cell, 0..50 main track,
 * 51..55 home column, 56 = finished.
 * Absolute track cell for progress 0..50: (START_OFFSET[player] + progress) % 52.
 */
public class LudoEngine {

    public static final int RED = 0;
    public static final int GREEN = 1;
    public static final int YELLOW = 2;
    public static final int BLUE = 3;

    public static final String[] PLAYER_NAMES = {"Red", "Green", "Yellow", "Blue"};
    public static final int[] START_OFFSET = {0, 13, 26, 39};
    public static final int[] SAFE_CELLS = {0, 8, 13, 21, 26, 34, 39, 47};

    public static final int BASE = -1;
    public static final int FINISHED = 56;

    public static final int PHASE_ROLL = 0;
    public static final int PHASE_MOVE = 1;
    public static final int PHASE_PASS = 2;   // rolled but cannot move; caller delays then passTurn()
    public static final int PHASE_FINISHED = 3;

    /** Main track cells as {column, row} on the 15x15 board. */
    public static final int[][] TRACK = {
        {1, 6}, {2, 6}, {3, 6}, {4, 6}, {5, 6},
        {6, 5}, {6, 4}, {6, 3}, {6, 2}, {6, 1}, {6, 0},
        {7, 0}, {8, 0},
        {8, 1}, {8, 2}, {8, 3}, {8, 4}, {8, 5},
        {9, 6}, {10, 6}, {11, 6}, {12, 6}, {13, 6}, {14, 6},
        {14, 7}, {14, 8},
        {13, 8}, {12, 8}, {11, 8}, {10, 8}, {9, 8},
        {8, 9}, {8, 10}, {8, 11}, {8, 12}, {8, 13}, {8, 14},
        {7, 14}, {6, 14},
        {6, 13}, {6, 12}, {6, 11}, {6, 10}, {6, 9},
        {5, 8}, {4, 8}, {3, 8}, {2, 8}, {1, 8}, {0, 8},
        {0, 7}, {0, 6}
    };

    /** Home columns, progress 51..55, per player. */
    public static final int[][][] HOME_COLUMNS = {
        {{1, 7}, {2, 7}, {3, 7}, {4, 7}, {5, 7}},       // Red
        {{7, 1}, {7, 2}, {7, 3}, {7, 4}, {7, 5}},       // Green
        {{13, 7}, {12, 7}, {11, 7}, {10, 7}, {9, 7}},   // Yellow
        {{7, 13}, {7, 12}, {7, 11}, {7, 10}, {7, 9}}    // Blue
    };

    /** Base token centres in grid units (cell centres are at x+0.5). */
    public static final float[][][] BASE_POSITIONS = {
        {{1.5f, 1.5f}, {3.5f, 1.5f}, {1.5f, 3.5f}, {3.5f, 3.5f}},     // Red
        {{10.5f, 1.5f}, {12.5f, 1.5f}, {10.5f, 3.5f}, {12.5f, 3.5f}}, // Green
        {{10.5f, 10.5f}, {12.5f, 10.5f}, {10.5f, 12.5f}, {12.5f, 12.5f}}, // Yellow
        {{1.5f, 10.5f}, {3.5f, 10.5f}, {1.5f, 12.5f}, {3.5f, 12.5f}}  // Blue
    };

    public static class MoveResult {
        public int player;
        public int token;
        public int fromProgress;
        public int toProgress;
        public int capturedCount;
        public boolean finishedToken;
        public boolean extraTurn;
        public boolean won;
    }

    public final int[][] tokens = new int[4][4];
    /** Seats taking part in this game (2P/3P games skip inactive seats). */
    public final boolean[] active = {true, true, true, true};
    public int turn = RED;
    public int dice = 0;
    public int phase = PHASE_ROLL;
    public int winner = -1;
    public int consecutiveSixes = 0;
    public String lastMessage = "";

    private final Random random = new Random();

    public LudoEngine() {
        reset();
    }

    public void reset() {
        resetGame(new boolean[]{true, true, true, true}, RED);
    }

    /**
     * Starts a fresh game with a subset of seats, e.g. 2 players
     * (Red vs Yellow) or 3 players. Turn rotation skips inactive seats.
     * If firstTurn is inactive, the next active seat starts.
     */
    public void resetGame(boolean[] activeSeats, int firstTurn) {
        for (int p = 0; p < 4; p++) {
            active[p] = activeSeats == null || activeSeats[p];
            for (int t = 0; t < 4; t++) {
                tokens[p][t] = BASE;
            }
        }
        if (activeCount() == 0) {
            for (int p = 0; p < 4; p++) active[p] = true;
        }
        turn = active[firstTurn] ? firstTurn : nextActiveSeat(firstTurn);
        dice = 0;
        phase = PHASE_ROLL;
        winner = -1;
        consecutiveSixes = 0;
        lastMessage = PLAYER_NAMES[turn] + " to roll";
    }

    public int activeCount() {
        int count = 0;
        for (int p = 0; p < 4; p++) {
            if (active[p]) count++;
        }
        return count;
    }

    /** Next active seat clockwise after the given seat. */
    public int nextActiveSeat(int from) {
        for (int i = 1; i <= 4; i++) {
            int seat = (from + i) % 4;
            if (active[seat]) return seat;
        }
        return from;
    }

    public static boolean isSafeCell(int absoluteCell) {
        for (int safe : SAFE_CELLS) {
            if (safe == absoluteCell) return true;
        }
        return false;
    }

    /** Absolute track cell 0..51, or -1 when the token is not on the main track. */
    public static int absoluteCell(int player, int progress) {
        if (progress < 0 || progress > 50) return -1;
        return (START_OFFSET[player] + progress) % 52;
    }

    public static boolean canMoveToken(int[][] board, int player, int token, int diceValue) {
        int progress = board[player][token];
        if (progress == FINISHED) return false;
        if (progress == BASE) return diceValue == 6;
        return progress + diceValue <= FINISHED;
    }

    public static List<Integer> legalMoves(int[][] board, int player, int diceValue) {
        List<Integer> moves = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            if (canMoveToken(board, player, t, diceValue)) moves.add(t);
        }
        return moves;
    }

    public List<Integer> currentLegalMoves() {
        if (phase != PHASE_MOVE) return new ArrayList<>();
        return legalMoves(tokens, turn, dice);
    }

    /**
     * Rolls the dice for the current player.
     * Returns the dice value. After the call, phase is PHASE_MOVE when a
     * move must be chosen, or PHASE_PASS when the turn must pass (no legal
     * move, or a third consecutive six). The caller should wait briefly so
     * the player can see the dice, then call passTurn().
     */
    public int rollDice() {
        return rollDice(random.nextInt(6) + 1);
    }

    public int rollDice(int value) {
        if (phase != PHASE_ROLL || winner != -1) return dice;
        dice = value;
        if (value == 6) {
            consecutiveSixes++;
        } else {
            consecutiveSixes = 0;
        }
        if (consecutiveSixes >= 3) {
            phase = PHASE_PASS;
            lastMessage = PLAYER_NAMES[turn] + " rolled three sixes - turn lost";
            return dice;
        }
        List<Integer> moves = legalMoves(tokens, turn, dice);
        if (moves.isEmpty()) {
            phase = PHASE_PASS;
            lastMessage = PLAYER_NAMES[turn] + " rolled " + dice + " - no move";
        } else {
            phase = PHASE_MOVE;
            lastMessage = PLAYER_NAMES[turn] + " rolled " + dice;
        }
        return dice;
    }

    /** Ends the current turn after a PHASE_PASS roll. */
    public void passTurn() {
        if (phase != PHASE_PASS) return;
        consecutiveSixes = 0;
        turn = nextActiveSeat(turn);
        phase = PHASE_ROLL;
        lastMessage = PLAYER_NAMES[turn] + " to roll";
    }

    /**
     * Applies a move for the current player. Returns null if the move is
     * not legal right now.
     */
    public MoveResult applyMove(int token) {
        if (phase != PHASE_MOVE || winner != -1) return null;
        if (token < 0 || token > 3) return null;
        if (!canMoveToken(tokens, turn, token, dice)) return null;

        MoveResult result = new MoveResult();
        result.player = turn;
        result.token = token;
        result.fromProgress = tokens[turn][token];

        int to = (result.fromProgress == BASE) ? 0 : result.fromProgress + dice;
        tokens[turn][token] = to;
        result.toProgress = to;
        result.finishedToken = (to == FINISHED);

        // Capture opponent tokens on the landing cell (main track only).
        int cell = absoluteCell(turn, to);
        if (cell >= 0 && !isSafeCell(cell)) {
            for (int p = 0; p < 4; p++) {
                if (p == turn) continue;
                for (int t = 0; t < 4; t++) {
                    if (absoluteCell(p, tokens[p][t]) == cell) {
                        tokens[p][t] = BASE;
                        result.capturedCount++;
                    }
                }
            }
        }

        if (finishedCount(turn) == 4) {
            winner = turn;
            phase = PHASE_FINISHED;
            result.won = true;
            lastMessage = PLAYER_NAMES[turn] + " wins the game";
            return result;
        }

        result.extraTurn = (dice == 6) || result.capturedCount > 0 || result.finishedToken;
        if (result.capturedCount > 0) {
            lastMessage = PLAYER_NAMES[turn] + " captured " + result.capturedCount
                    + (result.capturedCount == 1 ? " token" : " tokens");
        } else if (result.finishedToken) {
            lastMessage = PLAYER_NAMES[turn] + " brought a token home";
        } else if (result.fromProgress == BASE) {
            lastMessage = PLAYER_NAMES[turn] + " entered a token";
        } else {
            lastMessage = PLAYER_NAMES[turn] + " moved";
        }

        if (!result.extraTurn) {
            consecutiveSixes = 0;
            turn = nextActiveSeat(turn);
        }
        phase = PHASE_ROLL;
        return result;
    }

    public int finishedCount(int player) {
        int count = 0;
        for (int t = 0; t < 4; t++) {
            if (tokens[player][t] == FINISHED) count++;
        }
        return count;
    }

    /** Board centre coordinates (grid units) for drawing a token. */
    public static float[] tokenPosition(int player, int token, int progress) {
        if (progress == BASE) {
            return new float[]{BASE_POSITIONS[player][token][0],
                               BASE_POSITIONS[player][token][1]};
        }
        if (progress == FINISHED) {
            // Small cluster inside the centre, offset towards the player's side.
            float[][] offsets = {{-0.55f, 0f}, {0f, -0.55f}, {0.55f, 0f}, {0f, 0.55f}};
            float slot = (token - 1.5f) * 0.32f;
            float x = 7.5f + offsets[player][0] + (player % 2 == 0 ? 0f : slot);
            float y = 7.5f + offsets[player][1] + (player % 2 == 0 ? slot : 0f);
            return new float[]{x, y};
        }
        int[] cell;
        if (progress <= 50) {
            cell = TRACK[absoluteCell(player, progress)];
        } else {
            cell = HOME_COLUMNS[player][progress - 51];
        }
        return new float[]{cell[0] + 0.5f, cell[1] + 0.5f};
    }

    /**
     * Chooses a move for an AI player. Heuristic, highest score wins:
     * finish a token, capture, leave base, reach a safe cell, escape
     * danger, enter home column, then advance the furthest token.
     * A small random jitter breaks near-ties so games vary.
     * Returns -1 when there is no legal move.
     */
    public int chooseAiMove(int player, int diceValue) {
        return chooseAiMove(tokens, player, diceValue, random);
    }

    public static int chooseAiMove(int[][] board, int player, int diceValue, Random rng) {
        List<Integer> moves = legalMoves(board, player, diceValue);
        if (moves.isEmpty()) return -1;

        int bestToken = moves.get(0);
        double bestScore = -1e9;
        for (int token : moves) {
            double score = scoreMove(board, player, token, diceValue) + rng.nextDouble() * 4.0;
            if (score > bestScore) {
                bestScore = score;
                bestToken = token;
            }
        }
        return bestToken;
    }

    private static double scoreMove(int[][] board, int player, int token, int diceValue) {
        int from = board[player][token];
        int to = (from == BASE) ? 0 : from + diceValue;
        double score = to; // prefer advancing further tokens

        if (from == BASE) score += 55;                 // leave base
        if (to == FINISHED) score += 90;               // finish a token
        if (to >= 51 && from < 51 && from != BASE) score += 25; // enter home column

        int toCell = absoluteCell(player, to);
        if (toCell >= 0) {
            if (isSafeCell(toCell)) {
                score += 35;                           // land on a safe cell
            } else {
                int victims = 0;
                for (int p = 0; p < 4; p++) {
                    if (p == player) continue;
                    for (int t = 0; t < 4; t++) {
                        if (absoluteCell(p, board[p][t]) == toCell) victims++;
                    }
                }
                if (victims > 0) score += 70 + victims * 10; // capture
                if (isThreatened(board, player, toCell)) score -= 18;
            }
        }

        int fromCell = absoluteCell(player, from);
        if (fromCell >= 0 && !isSafeCell(fromCell)
                && isThreatened(board, player, fromCell)) {
            score += 30;                               // escape danger
        }
        return score;
    }

    /** True if an opponent token sits 1..6 cells behind the given cell. */
    private static boolean isThreatened(int[][] board, int player, int cell) {
        for (int p = 0; p < 4; p++) {
            if (p == player) continue;
            for (int t = 0; t < 4; t++) {
                int oppCell = absoluteCell(p, board[p][t]);
                if (oppCell < 0) continue;
                int distance = (cell - oppCell + 52) % 52;
                if (distance >= 1 && distance <= 6) return true;
            }
        }
        return false;
    }
}
