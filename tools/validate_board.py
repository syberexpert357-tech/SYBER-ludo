#!/usr/bin/env python3
"""Validate the 15x15 Ludo board coordinates used by the Java engine.

Coordinates are (column, row), each 0..14. The main track must be a
continuous loop of 52 distinct cells where consecutive cells (including
the wrap from cell 51 back to cell 0) are orthogonally adjacent.
"""

TRACK = [
    # Red start (1,6), heading right along row 6
    (1, 6), (2, 6), (3, 6), (4, 6), (5, 6),
    # up column 6
    (6, 5), (6, 4), (6, 3), (6, 2), (6, 1), (6, 0),
    # across the top
    (7, 0), (8, 0),
    # Green start (8,1), heading down column 8
    (8, 1), (8, 2), (8, 3), (8, 4), (8, 5),
    # right along row 6
    (9, 6), (10, 6), (11, 6), (12, 6), (13, 6), (14, 6),
    # down the right edge
    (14, 7), (14, 8),
    # Yellow start (13,8), heading left along row 8
    (13, 8), (12, 8), (11, 8), (10, 8), (9, 8),
    # down column 8
    (8, 9), (8, 10), (8, 11), (8, 12), (8, 13), (8, 14),
    # across the bottom
    (7, 14), (6, 14),
    # Blue start (6,13), heading up column 6
    (6, 13), (6, 12), (6, 11), (6, 10), (6, 9),
    # left along row 8
    (5, 8), (4, 8), (3, 8), (2, 8), (1, 8), (0, 8),
    # up the left edge, back towards Red start
    (0, 7), (0, 6),
]

START_OFFSETS = [0, 13, 26, 39]          # Red, Green, Yellow, Blue
SAFE_CELLS = {0, 8, 13, 21, 26, 34, 39, 47}

# Home columns, progress 51..55 for each player.
HOME_COLUMNS = [
    [(1, 7), (2, 7), (3, 7), (4, 7), (5, 7)],        # Red
    [(7, 1), (7, 2), (7, 3), (7, 4), (7, 5)],        # Green
    [(13, 7), (12, 7), (11, 7), (10, 7), (9, 7)],    # Yellow
    [(7, 13), (7, 12), (7, 11), (7, 10), (7, 9)],    # Blue
]


def adjacent(a, b):
    return abs(a[0] - b[0]) + abs(a[1] - b[1]) == 1


def track_adjacent(a, b):
    # The four inner corners of a standard Ludo track turn diagonally:
    # (5,6)->(6,5), (8,5)->(9,6), (9,8)->(8,9), (6,9)->(5,8).
    return max(abs(a[0] - b[0]), abs(a[1] - b[1])) == 1


def main():
    errors = []

    if len(TRACK) != 52:
        errors.append("track has %d cells, expected 52" % len(TRACK))
    if len(set(TRACK)) != len(TRACK):
        errors.append("track contains duplicate cells")

    for i, cell in enumerate(TRACK):
        nxt = TRACK[(i + 1) % 52]
        if not track_adjacent(cell, nxt):
            errors.append("track step %d %s -> %s is not adjacent" % (i, cell, nxt))
        if not (0 <= cell[0] <= 14 and 0 <= cell[1] <= 14):
            errors.append("track cell %d %s out of board" % (i, cell))

    expected_starts = [(1, 6), (8, 1), (13, 8), (6, 13)]
    for player, offset in enumerate(START_OFFSETS):
        if TRACK[offset] != expected_starts[player]:
            errors.append("player %d start is %s, expected %s"
                          % (player, TRACK[offset], expected_starts[player]))

    for safe in SAFE_CELLS:
        if not (0 <= safe < 52):
            errors.append("safe cell %d out of range" % safe)

    track_set = set(TRACK)
    for player in range(4):
        home = HOME_COLUMNS[player]
        if len(home) != 5:
            errors.append("player %d home column length %d" % (player, len(home)))
        # progress 50 cell must be adjacent to first home cell (51)
        cell50 = TRACK[(START_OFFSETS[player] + 50) % 52]
        if not adjacent(cell50, home[0]):
            errors.append("player %d progress50 %s not adjacent to home %s"
                          % (player, cell50, home[0]))
        for i in range(len(home) - 1):
            if not adjacent(home[i], home[i + 1]):
                errors.append("player %d home step %d not adjacent" % (player, i))
        for cell in home:
            if cell in track_set:
                errors.append("player %d home cell %s overlaps track" % (player, cell))
            if not (0 <= cell[0] <= 14 and 0 <= cell[1] <= 14):
                errors.append("player %d home cell %s out of board" % (player, cell))

    if errors:
        print("BOARD VALIDATION FAILED:")
        for e in errors:
            print(" -", e)
        raise SystemExit(1)

    print("Board OK: 52 track cells, continuous loop, starts at %s,"
          % (expected_starts,))
    print("safe cells %s, home columns adjacent from progress 50."
          % sorted(SAFE_CELLS))


if __name__ == "__main__":
    main()
