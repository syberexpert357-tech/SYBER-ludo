// SYBER Ludo — Authoritative Ludo King Rules + Heuristic AI
// Coordinates match tools/validate_board.py and server/server.py identically.

export const PLAYER_COLORS = ['Red', 'Green', 'Yellow', 'Blue'];

// 52-cell continuous outer loop (col, row), 0..14
export const TRACK = [
  [1, 6], [2, 6], [3, 6], [4, 6], [5, 6],
  [6, 5], [6, 4], [6, 3], [6, 2], [6, 1], [6, 0],
  [7, 0], [8, 0],
  [8, 1], [8, 2], [8, 3], [8, 4], [8, 5],
  [9, 6], [10, 6], [11, 6], [12, 6], [13, 6], [14, 6],
  [14, 7], [14, 8],
  [13, 8], [12, 8], [11, 8], [10, 8], [9, 8],
  [8, 9], [8, 10], [8, 11], [8, 12], [8, 13], [8, 14],
  [7, 14], [6, 14],
  [6, 13], [6, 12], [6, 11], [6, 10], [6, 9],
  [5, 8], [4, 8], [3, 8], [2, 8], [1, 8], [0, 8],
  [0, 7], [0, 6],
];

export const START_OFFSETS = [0, 13, 26, 39];
export const SAFE_CELLS = new Set([0, 8, 13, 21, 26, 34, 39, 47]);

// 5-cell colored home columns (progress 51..55); 56 is center finish crown
export const HOME_COLUMNS = [
  [[1, 7], [2, 7], [3, 7], [4, 7], [5, 7]],
  [[7, 1], [7, 2], [7, 3], [7, 4], [7, 5]],
  [[13, 7], [12, 7], [11, 7], [10, 7], [9, 7]],
  [[7, 13], [7, 12], [7, 11], [7, 10], [7, 9]],
];

// 4 yard pedestal coordinates in 15x15 grid space (matching inner white yard box)
export const BASE_POSITIONS = [
  [[1.8, 1.8], [3.2, 1.8], [1.8, 3.2], [3.2, 3.2]],       // Red top-left
  [[10.8, 1.8], [12.2, 1.8], [10.8, 3.2], [12.2, 3.2]],   // Green top-right
  [[10.8, 10.8], [12.2, 10.8], [10.8, 12.2], [12.2, 12.2]], // Yellow bottom-right
  [[1.8, 10.8], [3.2, 10.8], [1.8, 12.2], [3.2, 12.2]],   // Blue bottom-left
];

export const FINISH_POSITIONS = [
  [6.28, 7.0],  // Red center-left triangle
  [7.0, 6.28],  // Green center-top triangle
  [7.72, 7.0],  // Yellow center-right triangle
  [7.0, 7.72],  // Blue center-bottom triangle
];

export const BASE = -1;
export const FINISHED = 56;

export const PHASE = {
  ROLL: 'roll',
  MOVE: 'move',
  PASS: 'pass',
  FINISHED: 'finished',
};

export function absoluteCell(player, progress) {
  if (progress < 0 || progress > 50) return -1;
  return (START_OFFSETS[player] + progress) % 52;
}

export function gridCellForProgress(player, tokenIndex, progress) {
  if (progress < 0) {
    return BASE_POSITIONS[player][tokenIndex];
  }
  if (progress <= 50) {
    return TRACK[absoluteCell(player, progress)];
  }
  if (progress <= 55) {
    return HOME_COLUMNS[player][progress - 51];
  }
  return FINISH_POSITIONS[player];
}

export function activeSeatsForCount(count, humanSeat = 0) {
  if (count === 2) {
    const opp = (humanSeat + 2) % 4;
    const set = new Set([humanSeat, opp]);
    return [0, 1, 2, 3].map((s) => set.has(s));
  }
  if (count === 3) {
    const skip = (humanSeat + 3) % 4;
    return [0, 1, 2, 3].map((s) => s !== skip);
  }
  return [true, true, true, true];
}

export class LudoEngine {
  constructor() {
    this.reset();
  }

  reset({ playerCount = 4, humanSeat = 0, activeSeats = null } = {}) {
    this.tokens = [
      [-1, -1, -1, -1],
      [-1, -1, -1, -1],
      [-1, -1, -1, -1],
      [-1, -1, -1, -1],
    ];
    this.activeSeats = activeSeats ? [...activeSeats] : activeSeatsForCount(playerCount, humanSeat);
    this.turn = this.activeSeats[humanSeat] ? humanSeat : this.activeSeats.findIndex(Boolean);
    this.dice = 6;
    this.phase = PHASE.ROLL;
    this.consecutiveSixes = 0;
    this.winner = -1;
    this.finishOrder = [];
  }

  canMove(player, token, diceVal) {
    if (!this.activeSeats[player]) return false;
    const prog = this.tokens[player][token];
    if (prog === FINISHED) return false;
    if (prog === BASE) return diceVal === 6;
    return prog + diceVal <= FINISHED;
  }

  legalMoves(player = this.turn, diceVal = this.dice) {
    const out = [];
    for (let t = 0; t < 4; t++) {
      if (this.canMove(player, t, diceVal)) out.push(t);
    }
    return out;
  }

  isFinished(player) {
    return this.tokens[player].every((p) => p === FINISHED);
  }

  rollDice(forced = null) {
    if (this.phase !== PHASE.ROLL || this.winner >= 0) return null;
    const val = forced ?? (1 + Math.floor(Math.random() * 6));
    this.dice = val;

    if (val === 6) {
      this.consecutiveSixes += 1;
      if (this.consecutiveSixes >= 3) {
        this.consecutiveSixes = 0;
        this.phase = PHASE.PASS;
        return { value: val, forfeited: true, legal: [] };
      }
    } else {
      this.consecutiveSixes = 0;
    }

    const legal = this.legalMoves(this.turn, val);
    this.phase = legal.length ? PHASE.MOVE : PHASE.PASS;
    return { value: val, forfeited: false, legal };
  }

  moveToken(tokenIndex) {
    if (this.phase !== PHASE.MOVE || this.winner >= 0) return null;
    if (!this.canMove(this.turn, tokenIndex, this.dice)) return null;

    const p = this.turn;
    const fromProg = this.tokens[p][tokenIndex];
    const toProg = fromProg === BASE ? 0 : fromProg + this.dice;
    this.tokens[p][tokenIndex] = toProg;

    const pathProgs = [];
    if (fromProg === BASE) {
      pathProgs.push(0);
    } else {
      for (let step = fromProg + 1; step <= toProg; step++) pathProgs.push(step);
    }

    // Check capture on track cells
    const captures = [];
    const cell = absoluteCell(p, toProg);
    const landedSafe = cell >= 0 && SAFE_CELLS.has(cell);
    if (cell >= 0 && !landedSafe) {
      for (let op = 0; op < 4; op++) {
        if (op === p || !this.activeSeats[op]) continue;
        for (let ot = 0; ot < 4; ot++) {
          if (absoluteCell(op, this.tokens[op][ot]) === cell) {
            const capFrom = this.tokens[op][ot];
            this.tokens[op][ot] = BASE;
            captures.push({ player: op, token: ot, fromProg: capFrom });
          }
        }
      }
    }

    const finishedToken = toProg === FINISHED;
    const playerWon = this.isFinished(p);
    if (playerWon && !this.finishOrder.includes(p)) {
      this.finishOrder.push(p);
      if (this.winner === -1) {
        this.winner = p;
      }
    }

    const extraTurn = !playerWon && (this.dice === 6 || captures.length > 0 || finishedToken);
    if (playerWon) {
      this.phase = PHASE.FINISHED;
    } else if (extraTurn) {
      this.phase = PHASE.ROLL;
    } else {
      this.phase = PHASE.PASS;
    }

    return {
      player: p,
      token: tokenIndex,
      fromProg,
      toProg,
      pathProgs,
      captures,
      landedSafe,
      finishedToken,
      playerWon,
      extraTurn,
    };
  }

  advanceTurn() {
    if (this.winner >= 0) {
      this.phase = PHASE.FINISHED;
      return this.turn;
    }
    this.consecutiveSixes = 0;
    for (let i = 1; i <= 4; i++) {
      const next = (this.turn + i) % 4;
      if (this.activeSeats[next] && !this.isFinished(next)) {
        this.turn = next;
        this.phase = PHASE.ROLL;
        return next;
      }
    }
    return this.turn;
  }

  _isThreatened(player, cell) {
    for (let op = 0; op < 4; op++) {
      if (op === player || !this.activeSeats[op]) continue;
      for (let ot = 0; ot < 4; ot++) {
        const oppCell = absoluteCell(op, this.tokens[op][ot]);
        if (oppCell < 0) continue;
        const dist = (cell - oppCell + 52) % 52;
        if (dist >= 1 && dist <= 6) return true;
      }
    }
    return false;
  }

  chooseBestMove(player = this.turn, diceVal = this.dice) {
    const moves = this.legalMoves(player, diceVal);
    if (!moves.length) return -1;
    let best = moves[0];
    let bestScore = -1e9;

    for (const t of moves) {
      const frm = this.tokens[player][t];
      const to = frm === BASE ? 0 : frm + diceVal;
      let score = to * 0.9 + Math.random() * 1.5;

      if (frm === BASE) score += 58;
      if (to === FINISHED) score += 95;
      if (to >= 51 && frm >= 0 && frm < 51) score += 28;

      const toCell = absoluteCell(player, to);
      if (toCell >= 0) {
        if (SAFE_CELLS.has(toCell)) {
          score += 38;
        } else {
          let victims = 0;
          for (let op = 0; op < 4; op++) {
            if (op === player || !this.activeSeats[op]) continue;
            for (let ot = 0; ot < 4; ot++) {
              if (absoluteCell(op, this.tokens[op][ot]) === toCell) victims++;
            }
          }
          if (victims > 0) score += 75 + victims * 12;
          if (this._isThreatened(player, toCell)) score -= 20;
        }
      }

      const frmCell = absoluteCell(player, frm);
      if (frmCell >= 0 && !SAFE_CELLS.has(frmCell) && this._isThreatened(player, frmCell)) {
        score += 32;
      }

      if (score > bestScore) {
        bestScore = score;
        best = t;
      }
    }
    return best;
  }
}
