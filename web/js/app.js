// SYBER Ludo — Main Web Application Controller
import { LudoAudio } from './audio.js';
import { LudoEngine, PHASE, PLAYER_COLORS, activeSeatsForCount } from './engine.js';
import { LudoScene3D, Dice3DWidget, PLAYER_PALETTE, BOARD_THEMES } from './scene3d.js';

const TOKEN_SKINS = [
  { id: 'classic', name: 'Classic Glossy', desc: 'Ludo King lacquer finish', cost: 0, currency: 'coins' },
  { id: 'crystal', name: 'Crystal Jewel', desc: 'Translucent gemstone gloss', cost: 800, currency: 'coins' },
  { id: 'crown', name: 'Royal Crown', desc: 'Miniature gold crown pawns', cost: 1500, currency: 'coins' },
  { id: 'neon', name: 'Neon Cyber', desc: 'Glowing cyber rim sheen', cost: 20, currency: 'gems' },
];

const VIBE_LINES = [
  'Ajao yaar, aaj board pe raaj karte hain!',
  'Oye hoye, 6 aa gaya! Ab chal dikhao!',
  'Kya baat hai, goti kaat di!',
  'Safe star pe pahunch gaye, tension free!',
  'Zabardast jeet, Ludo King ban gaye!',
];

const audio = new LudoAudio();
const engine = new LudoEngine();
const scene3d = new LudoScene3D(document.getElementById('scene-wrap'));
const dice3d = new Dice3DWidget(document.getElementById('dice-3d-canvas'));

const state = {
  screen: 'home',
  mode: 'computer', // 'computer' | 'local' | 'online'
  playerCount: 4,
  humanSeat: 0,
  seatNames: ['SYBER', 'Zoya', 'Bilal', 'Hamza'],
  seatHuman: [true, false, false, false],
  coins: Number(localStorage.getItem('syber_ludo_coins') || 1250),
  gems: Number(localStorage.getItem('syber_ludo_gems') || 25),
  theme: localStorage.getItem('syber_ludo_theme') || 'royal',
  tokenSkin: localStorage.getItem('syber_ludo_skin') || 'classic',
  ownedSkins: JSON.parse(localStorage.getItem('syber_ludo_owned') || '["classic"]'),
  vibeOn: true,
  busy: false,
  matchId: 0,
  online: { serverUrl: '', code: '', playerId: '', seat: 0, pollTimer: null, lastVer: -1 },
};

// Apply persisted theme & skin immediately so Home background reflects selection
scene3d.applyTheme(state.theme);
scene3d.applyTokenSkin(state.tokenSkin);
scene3d.syncBoardFromEngine(engine);

// ---------- Helpers ----------
const $ = (id) => document.getElementById(id);

function saveWallet() {
  localStorage.setItem('syber_ludo_coins', String(state.coins));
  localStorage.setItem('syber_ludo_gems', String(state.gems));
  localStorage.setItem('syber_ludo_theme', state.theme);
  localStorage.setItem('syber_ludo_skin', state.tokenSkin);
  localStorage.setItem('syber_ludo_owned', JSON.stringify(state.ownedSkins));
  $('coins-val').textContent = state.coins;
  $('gems-val').textContent = state.gems;
  $('game-coins').textContent = state.coins;
}

let toastTimer = null;
function showVibe(msg) {
  if (!state.vibeOn) return;
  const el = $('vibe-toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 2600);
}

function updateSoundButtons() {
  const txt = audio.isMuted() ? '🔇' : '🔊';
  $('btn-mute-home').textContent = txt;
  $('btn-mute-game').textContent = txt;
  const dockSound = document.querySelector('[data-action="mute"] span');
  if (dockSound) dockSound.textContent = txt;
}

function updateThemeLabels() {
  const label = BOARD_THEMES[state.theme]?.label || 'Royal';
  $('btn-theme-home').textContent = `🎨 ${label.split(' ')[0]}`;
}

function cycleTheme() {
  audio.click();
  const keys = Object.keys(BOARD_THEMES);
  state.theme = keys[(keys.indexOf(state.theme) + 1) % keys.length];
  scene3d.applyTheme(state.theme);
  saveWallet();
  updateThemeLabels();
  showVibe(`${BOARD_THEMES[state.theme].label} theme activated!`);
}

function switchScreen(name) {
  state.screen = name;
  $('screen-home').classList.toggle('hidden', name !== 'home');
  $('screen-game').classList.toggle('hidden', name !== 'game');
  scene3d.idleOrbit = name === 'home';
  scene3d.resize();
}

function closeModal() {
  $('modal-backdrop').classList.add('hidden');
}

function openModal(html) {
  const card = $('modal-card');
  card.innerHTML = html;
  $('modal-backdrop').classList.remove('hidden');
  const closeBtn = card.querySelector('.close-x');
  if (closeBtn) closeBtn.addEventListener('click', () => { audio.click(); closeModal(); });
}

// ---------- Game HUD Refresh ----------
function refreshHUD() {
  for (let p = 0; p < 4; p++) {
    const card = $(`hud-seat-${p}`);
    if (!card) continue;
    const active = engine.activeSeats[p];
    card.classList.toggle('inactive-seat', !active);
    card.classList.toggle('active-turn', active && engine.turn === p && engine.winner === -1);
    card.querySelector('.p-name').textContent = state.seatNames[p] || PLAYER_COLORS[p];
    const doneCount = engine.tokens[p].filter((v) => v >= 56).length;
    card.querySelector('.p-stars').textContent = '★'.repeat(doneCount) + '☆'.repeat(4 - doneCount);
  }

  const isHumanTurn =
    engine.winner === -1 &&
    (state.mode !== 'online'
      ? state.seatHuman[engine.turn]
      : engine.turn === state.online.seat);

  const canHumanRoll = !state.busy && engine.phase === PHASE.ROLL && isHumanTurn;
  $('dice-tray').classList.toggle('can-roll', canHumanRoll);
  $('dice-cta').textContent = canHumanRoll ? 'TAP DICE' : engine.phase === PHASE.MOVE ? 'PICK PAWN' : 'WAIT...';

  if (engine.winner >= 0) {
    $('game-status-msg').textContent = `🏆 ${state.seatNames[engine.winner]} Won the Match!`;
  } else if (engine.phase === PHASE.ROLL) {
    $('game-status-msg').textContent = `${state.seatNames[engine.turn]}'s Turn — Roll 3D Dice`;
  } else if (engine.phase === PHASE.MOVE) {
    $('game-status-msg').textContent = `${state.seatNames[engine.turn]} rolled ${engine.dice} — Tap Glowing Pawn`;
  } else {
    $('game-status-msg').textContent = `Passing turn...`;
  }
}

// ---------- Setup Modals (High-Contrast Inputs) ----------
function openSetupModal(mode) {
  audio.click();
  state.mode = mode;
  let count = state.playerCount;
  let hSeat = state.humanSeat;
  const names = [...state.seatNames];

  const render = () => {
    const seats = activeSeatsForCount(count, hSeat);
    openModal(`
      <div class="modal-header">
        <h2 class="modal-title">${mode === 'computer' ? '🤖 VS Computer Setup' : '👥 Pass N Play Setup'}</h2>
        <button class="close-x">✕</button>
      </div>
      <div>
        <div class="section-label">Players</div>
        <div class="seg-row">
          ${[2, 3, 4].map((n) => `<button class="seg-btn ${count === n ? 'selected' : ''}" data-count="${n}">${n} Players</button>`).join('')}
        </div>
      </div>
      ${mode === 'computer' ? `
      <div>
        <div class="section-label">Choose Your Color</div>
        <div class="color-row">
          ${PLAYER_PALETTE.map((pal, idx) => `
            <button class="color-chip ${hSeat === idx ? 'selected' : ''}" data-seat="${idx}" style="background:${pal.hex}">
              ${pal.name}
            </button>
          `).join('')}
        </div>
      </div>` : ''}
      <div>
        <div class="section-label">Player Names (High Contrast)</div>
        <div class="input-grid">
          ${[0, 1, 2, 3].map((s) => seats[s] ? `
            <div class="input-row">
              <div class="seat-badge" style="background:${PLAYER_PALETTE[s].hex}"></div>
              <input class="royal-input" data-name-idx="${s}" maxlength="16"
                value="${names[s]}" placeholder="Enter ${PLAYER_COLORS[s]} player name" />
            </div>
          ` : '').join('')}
        </div>
      </div>
      <button id="btn-start-match" class="btn-3d btn-green" style="padding:14px;font-size:16px">
        🎲 START 3D MATCH
      </button>
    `);

    const card = $('modal-card');
    card.querySelectorAll('[data-count]').forEach((b) => {
      b.onclick = () => { audio.click(); count = Number(b.dataset.count); render(); };
    });
    card.querySelectorAll('[data-seat]').forEach((b) => {
      b.onclick = () => { audio.click(); hSeat = Number(b.dataset.seat); render(); };
    });
    card.querySelectorAll('[data-name-idx]').forEach((inp) => {
      inp.oninput = () => { names[Number(inp.dataset.nameIdx)] = inp.value; };
    });
    $('btn-start-match').onclick = () => {
      audio.click();
      state.playerCount = count;
      state.humanSeat = hSeat;
      state.seatNames = names.map((v, i) => (v || '').trim() || PLAYER_COLORS[i]);
      state.seatHuman = mode === 'computer'
        ? [0, 1, 2, 3].map((s) => s === hSeat)
        : activeSeatsForCount(count, 0);
      closeModal();
      startOfflineMatch();
    };
  };
  render();
}

function openShopModal() {
  audio.click();
  const render = () => {
    openModal(`
      <div class="modal-header">
        <h2 class="modal-title">👑 Royal 3D Shop</h2>
        <button class="close-x">✕</button>
      </div>
      <div class="pill" style="justify-content:center">🪙 ${state.coins} Coins &nbsp;•&nbsp; 💎 ${state.gems} Gems</div>
      <div class="shop-grid">
        ${TOKEN_SKINS.map((sk) => {
          const owned = state.ownedSkins.includes(sk.id);
          const eq = state.tokenSkin === sk.id;
          return `
            <div class="shop-item ${eq ? 'equipped' : ''}">
              <div style="font-weight:900;font-size:14px">${sk.name}</div>
              <div style="font-size:11px;color:#cbd5e1">${sk.desc}</div>
              <button class="btn-3d ${eq ? 'btn-green' : owned ? 'btn-blue' : 'btn-gold'}" data-skin="${sk.id}">
                ${eq ? '✓ EQUIPPED' : owned ? 'EQUIP' : `${sk.cost} ${sk.currency === 'gems' ? '💎' : '🪙'}`}
              </button>
            </div>
          `;
        }).join('')}
      </div>
      <div class="section-label" style="margin-top:4px">Board Themes</div>
      <div class="seg-row">
        ${Object.entries(BOARD_THEMES).map(([k, v]) => `
          <button class="seg-btn ${state.theme === k ? 'selected' : ''}" data-btheme="${k}">${v.label.split(' ')[0]}</button>
        `).join('')}
      </div>
    `);

    const card = $('modal-card');
    card.querySelectorAll('[data-skin]').forEach((b) => {
      b.onclick = () => {
        const sk = TOKEN_SKINS.find((x) => x.id === b.dataset.skin);
        if (!sk) return;
        if (!state.ownedSkins.includes(sk.id)) {
          if (sk.currency === 'gems' && state.gems < sk.cost) return showVibe('Not enough gems!');
          if (sk.currency === 'coins' && state.coins < sk.cost) return showVibe('Not enough coins!');
          if (sk.currency === 'gems') state.gems -= sk.cost;
          else state.coins -= sk.cost;
          state.ownedSkins.push(sk.id);
        }
        state.tokenSkin = sk.id;
        scene3d.applyTokenSkin(sk.id);
        saveWallet();
        audio.safe();
        render();
      };
    });
    card.querySelectorAll('[data-btheme]').forEach((b) => {
      b.onclick = () => {
        state.theme = b.dataset.btheme;
        scene3d.applyTheme(state.theme);
        saveWallet();
        updateThemeLabels();
        audio.click();
        render();
      };
    });
  };
  render();
}

function openRulesModal() {
  audio.click();
  openModal(`
    <div class="modal-header">
      <h2 class="modal-title">📜 Ludo King 3D Rules</h2>
      <button class="close-x">✕</button>
    </div>
    <div style="font-size:13px;line-height:1.55;color:#e2eeff">
      <p><b>1. Roll a 6</b> on the 3D Dice Tray to bring a glossy pawn out onto your colored Start square.</p>
      <p><b>2. Extra Turns:</b> Rolling a <b>6</b>, capturing an opponent's pawn, or reaching the center Crown grants a bonus roll!</p>
      <p><b>3. Three 6s Rule:</b> Rolling three 6s in a row forfeits the third turn.</p>
      <p><b>4. Safe Stars:</b> Pawns on Star tiles (★) cannot be captured.</p>
      <p><b>5. Victory:</b> Bring all 4 pawns to the 3D Center Crown with exact rolls to win +200 Coins!</p>
    </div>
    <button class="btn-3d btn-gold" onclick="document.querySelector('.close-x').click()">GOT IT!</button>
  `);
}

function openOnlineModal() {
  audio.click();
  const isOffline =
    window.location.hostname === 'appassets.androidplatform.net' ||
    window.location.hostname.endsWith('github.io') ||
    window.location.protocol === 'file:';
  openModal(`
    <div class="modal-header">
      <h2 class="modal-title">🌐 Online Multiplayer</h2>
      <button class="close-x">✕</button>
    </div>
    <div style="font-size:13px;color:#dbeafe;line-height:1.45">
      ${isOffline
        ? 'You are running the <b>100% Offline 3D Edition</b>. Play <b>VS Computer</b> or <b>Pass N Play</b> anytime — Online Rooms require a hosted <code>server.py</code> backend.'
        : 'Quick Join or Room Code multiplayer connects to the Python <code>server.py</code> API on this host.'}
    </div>
    <div class="input-row">
      <input id="inp-online-name" class="royal-input" value="${state.seatNames[0]}" placeholder="Your display name" maxlength="16" />
    </div>
    <div class="input-row">
      <input id="inp-room-code" class="royal-input" placeholder="6-letter Room Code (optional)" maxlength="8" style="text-transform:uppercase" />
    </div>
    <div class="promo-row" style="max-width:100%">
      <button id="btn-quick-online" class="btn-3d btn-blue">⚡ QUICK MATCH</button>
      <button id="btn-join-code" class="btn-3d btn-green">🔑 JOIN CODE</button>
    </div>
    <button id="btn-create-private" class="btn-3d btn-purple" style="padding:12px">🛡️ CREATE PRIVATE ROOM</button>
  `);

  const base = window.location.origin;
  const getName = () => ($('inp-online-name').value || 'SYBER').trim();

  async function req(path, body) {
    if (isOffline) {
      throw new Error('Offline 3D APK — play VS Computer or Pass N Play!');
    }
    const res = await fetch(`${base}${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    const raw = await res.text();
    let d = {};
    try { d = JSON.parse(raw); } catch { d = {}; }
    if (!res.ok) throw new Error(d.error || 'Server unavailable');
    return d;
  }

  $('btn-quick-online').onclick = async () => {
    try {
      const d = await req('/rooms/quick', { name: getName() });
      showVibe(`Room ${d.code} joined! Waiting for players...`);
      await req(`/rooms/${d.code}/start`, { playerId: d.playerId }).catch(() => {});
      closeModal();
      openSetupModal('computer'); // fallback seamless if solo
    } catch (e) {
      showVibe(e.message || 'Online server offline — use VS Computer!');
    }
  };
  $('btn-join-code').onclick = async () => {
    const code = ($('inp-room-code').value || '').trim().toUpperCase();
    if (!code) return showVibe('Enter a 6-letter room code');
    try {
      const d = await req(`/rooms/${code}/join`, { name: getName() });
      showVibe(`Joined room ${d.code}!`);
      closeModal();
    } catch (e) {
      showVibe(e.message);
    }
  };
  $('btn-create-private').onclick = async () => {
    try {
      const d = await req('/rooms', { name: getName(), private: true });
      showVibe(`Private Room Code: ${d.code}`);
      closeModal();
    } catch (e) {
      showVibe(e.message);
    }
  };
}

// ---------- Match Execution Loop ----------
function startOfflineMatch() {
  state.matchId += 1;
  state.busy = false;
  engine.reset({ playerCount: state.playerCount, humanSeat: state.humanSeat });
  scene3d.syncBoardFromEngine(engine);
  switchScreen('game');
  refreshHUD();
  showVibe(VIBE_LINES[0]);
  maybeTriggerAI();
}

async function performRoll() {
  if (state.busy || engine.phase !== PHASE.ROLL || engine.winner >= 0) return;
  const myMatch = state.matchId;
  state.busy = true;
  refreshHUD();

  audio.dice();
  const res = engine.rollDice();
  if (!res) {
    state.busy = false;
    refreshHUD();
    return;
  }

  await dice3d.rollTo(res.value);
  if (myMatch !== state.matchId) return;

  if (res.forfeited) {
    audio.forfeit();
    showVibe(`${state.seatNames[engine.turn]} rolled 3 sixes! Turn lost!`);
    engine.advanceTurn();
    state.busy = false;
    refreshHUD();
    maybeTriggerAI();
    return;
  }

  if (res.value === 6 && res.legal.length > 0) {
    audio.sixBonus();
    showVibe(VIBE_LINES[1]);
  }

  if (res.legal.length === 0) {
    await new Promise((r) => setTimeout(r, 420));
    if (myMatch !== state.matchId) return;
    engine.advanceTurn();
    state.busy = false;
    refreshHUD();
    maybeTriggerAI();
    return;
  }

  scene3d.setLegalHighlights(engine.turn, res.legal);
  state.busy = false;
  refreshHUD();

  // Auto-move if human has only 1 legal move (optional snappy feel? keep interactive unless only 1 token on exact spot, wait: keeping tap-to-move feels tactile, or if all legal tokens are on base!)
  if (!state.seatHuman[engine.turn]) {
    maybeTriggerAI();
  }
}

async function performMove(tokenIndex) {
  if (state.busy || engine.phase !== PHASE.MOVE || engine.winner >= 0) return;
  const myMatch = state.matchId;
  const res = engine.moveToken(tokenIndex);
  if (!res) return;

  state.busy = true;
  scene3d.setLegalHighlights(engine.turn, []);
  refreshHUD();

  await scene3d.playMoveAnimation(res, engine, (stepIdx) => audio.hop(stepIdx));
  if (myMatch !== state.matchId) return;

  if (res.captures.length > 0) {
    audio.capture();
    showVibe(VIBE_LINES[2]);
  } else if (res.finishedToken) {
    audio.finishToken();
  } else if (res.landedSafe) {
    audio.safe();
    showVibe(VIBE_LINES[3]);
  }

  if (res.playerWon) {
    audio.win();
    showVibe(VIBE_LINES[4]);
    if (state.seatHuman[res.player]) {
      state.coins += 200;
      saveWallet();
    }
    state.busy = false;
    refreshHUD();
    setTimeout(() => {
      if (myMatch === state.matchId && state.screen === 'game') {
        openModal(`
          <div class="modal-header">
            <h2 class="modal-title">👑 VICTORY ROYALE!</h2>
            <button class="close-x">✕</button>
          </div>
          <div style="text-align:center;font-size:18px;font-weight:900;color:#fff">
            ${state.seatNames[res.player]} (${PLAYER_COLORS[res.player]}) Won!
          </div>
          <div style="text-align:center;font-size:14px;color:#ffd44d;font-weight:800">
            Reward: +200 🪙 Coins
          </div>
          <button id="btn-play-again" class="btn-3d btn-green" style="padding:14px">🔄 PLAY AGAIN</button>
        `);
        $('btn-play-again').onclick = () => { closeModal(); startOfflineMatch(); };
      }
    }, 950);
    return;
  }

  if (!res.extraTurn) {
    engine.advanceTurn();
    audio.turn();
  }

  state.busy = false;
  refreshHUD();
  maybeTriggerAI();
}

function maybeTriggerAI() {
  if (state.screen !== 'game' || engine.winner >= 0) return;
  if (state.seatHuman[engine.turn]) return;

  const myMatch = state.matchId;
  setTimeout(async () => {
    if (myMatch !== state.matchId || state.screen !== 'game') return;
    if (engine.phase === PHASE.ROLL) {
      await performRoll();
    }
    if (myMatch !== state.matchId || state.screen !== 'game') return;
    if (engine.phase === PHASE.MOVE && !state.seatHuman[engine.turn]) {
      await new Promise((r) => setTimeout(r, 260));
      if (myMatch !== state.matchId) return;
      const pick = engine.chooseBestMove();
      if (pick >= 0) await performMove(pick);
    }
  }, 420);
}

// ---------- Wire Events ----------
scene3d.onPawnPick = (player, token) => {
  if (state.screen !== 'game' || state.busy) return;
  if (!state.seatHuman[engine.turn] || player !== engine.turn) return;
  performMove(token);
};

$('dice-tray').addEventListener('click', () => {
  if (state.screen !== 'game' || state.busy) return;
  if (!state.seatHuman[engine.turn]) return;
  performRoll();
});

window.addEventListener('keydown', (ev) => {
  if (ev.code !== 'Space' && ev.code !== 'Enter') return;
  const tag = document.activeElement?.tagName;
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || tag === 'BUTTON') return;
  if (!$('modal-backdrop').classList.contains('hidden')) return;
  if (state.screen !== 'game' || state.busy) return;
  if (engine.phase !== PHASE.ROLL || !state.seatHuman[engine.turn]) return;
  ev.preventDefault();
  performRoll();
});

window.__SYBER_DEBUG__ = () => ({
  screen: state.screen,
  mode: state.mode,
  turn: engine.turn,
  phase: engine.phase,
  dice: engine.dice,
  busy: state.busy,
  winner: engine.winner,
  tokens: engine.tokens.map((r) => [...r]),
});

window.__SYBER_ON_BACK__ = () => {
  if (!$('modal-backdrop').classList.contains('hidden')) {
    closeModal();
    return true;
  }
  if (state.screen === 'game') {
    $('btn-exit-game').click();
    return true;
  }
  return false;
};

$('btn-vs-ai').onclick = () => openSetupModal('computer');
$('btn-pass-play').onclick = () => openSetupModal('local');
$('btn-online').onclick = () => openOnlineModal();
$('btn-rules').onclick = () => openRulesModal();
$('btn-shop-quick').onclick = () => openShopModal();

$('btn-daily').onclick = () => {
  const now = Math.floor(Date.now() / 1000);
  const last = Number(localStorage.getItem('syber_ludo_daily') || 0);
  if (now - last < 86400) {
    audio.click();
    return showVibe('Daily bonus already claimed today!');
  }
  localStorage.setItem('syber_ludo_daily', String(now));
  state.coins += 100;
  saveWallet();
  audio.sixBonus();
  showVibe('Daily Bonus +100 Coins added!');
};

$('btn-mute-home').onclick = $('btn-mute-game').onclick = () => {
  audio.setMuted(!audio.isMuted());
  updateSoundButtons();
};
$('btn-theme-home').onclick = $('btn-theme-game').onclick = cycleTheme;

$('btn-exit-game').onclick = () => {
  audio.click();
  state.matchId += 1;
  state.busy = false;
  switchScreen('home');
};

$('btn-chat-quick').onclick = () => {
  audio.click();
  const lines = ['Chalo shuru karein!', 'Bach ke rehna!', 'Badla zaroor lunga!', 'GG well played!'];
  showVibe(`${state.seatNames[0]}: ${lines[Math.floor(Math.random() * lines.length)]}`);
};
$('btn-emoji-quick').onclick = () => {
  audio.safe();
  const em = ['😎🔥', '👑🎯', '😂🎲', '⚡💥'];
  showVibe(`${state.seatNames[0]}: ${em[Math.floor(Math.random() * em.length)]}`);
};
$('btn-vibe-toggle').onclick = () => {
  state.vibeOn = !state.vibeOn;
  audio.click();
  if (state.vibeOn) showVibe('Friendly Vibe ON!');
};

document.querySelectorAll('.dock-tab').forEach((tab) => {
  tab.onclick = () => {
    const act = tab.dataset.action;
    if (act === 'shop') openShopModal();
    else if (act === 'theme') cycleTheme();
    else if (act === 'rules') openRulesModal();
    else if (act === 'mute') { audio.setMuted(!audio.isMuted()); updateSoundButtons(); }
    else { audio.click(); switchScreen('home'); }
  };
});

saveWallet();
updateSoundButtons();
updateThemeLabels();
