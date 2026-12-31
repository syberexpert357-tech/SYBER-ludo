// SYBER Ludo — Studio Web Audio SFX Engine (upgraded from claude's LudoAudio pattern)
// Synthesizes crisp, warm Ludo King-style tactile audio with zero external files.

export class LudoAudio {
  constructor() {
    this.ctx = null;
    this.master = null;
    this.muted = localStorage.getItem('syber_ludo_muted') === '1';
    this.noiseBuf = null;
    this._unlockBound = () => this.ensure();
    window.addEventListener('pointerdown', this._unlockBound, { passive: true });
    window.addEventListener('keydown', this._unlockBound, { passive: true });
  }

  ensure() {
    try {
      if (!this.ctx) {
        const AC = window.AudioContext || window.webkitAudioContext;
        if (!AC) return null;
        this.ctx = new AC();
        this.master = this.ctx.createGain();
        this.master.gain.value = this.muted ? 0 : 0.65;
        this.master.connect(this.ctx.destination);
        this.noiseBuf = this._makeNoiseBuffer(0.35);
      }
      if (this.ctx.state === 'suspended') {
        this.ctx.resume().catch(() => {});
      }
      return this.ctx;
    } catch {
      return null;
    }
  }

  setMuted(m) {
    this.muted = !!m;
    localStorage.setItem('syber_ludo_muted', this.muted ? '1' : '0');
    if (this.master && this.ctx) {
      this.master.gain.setTargetAtTime(this.muted ? 0 : 0.65, this.ctx.currentTime, 0.02);
    }
  }

  isMuted() {
    return this.muted;
  }

  _makeNoiseBuffer(dur = 0.3) {
    const sr = this.ctx.sampleRate;
    const len = Math.floor(sr * dur);
    const buf = this.ctx.createBuffer(1, len, sr);
    const ch = buf.getChannelData(0);
    for (let i = 0; i < len; i++) {
      ch[i] = Math.random() * 2 - 1;
    }
    return buf;
  }

  _tone({ freq = 520, freqEnd = null, type = 'sine', start = 0, dur = 0.14, gain = 0.25, attack = 0.005 }) {
    const c = this.ensure();
    if (!c || this.muted) return;
    const t0 = c.currentTime + start;
    const o = c.createOscillator();
    const g = c.createGain();
    o.type = type;
    o.frequency.setValueAtTime(freq, t0);
    if (freqEnd !== null) {
      o.frequency.exponentialRampToValueAtTime(Math.max(24, freqEnd), t0 + dur);
    }
    g.gain.setValueAtTime(0.0001, t0);
    g.gain.linearRampToValueAtTime(gain, t0 + attack);
    g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur);
    o.connect(g);
    g.connect(this.master);
    o.start(t0);
    o.stop(t0 + dur + 0.02);
  }

  _noiseHit({ filterFreq = 1600, q = 2.2, start = 0, dur = 0.045, gain = 0.22 }) {
    const c = this.ensure();
    if (!c || this.muted || !this.noiseBuf) return;
    const t0 = c.currentTime + start;
    const src = c.createBufferSource();
    src.buffer = this.noiseBuf;
    const bp = c.createBiquadFilter();
    bp.type = 'bandpass';
    bp.frequency.setValueAtTime(filterFreq, t0);
    bp.Q.setValueAtTime(q, t0);
    const g = c.createGain();
    g.gain.setValueAtTime(gain, t0);
    g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur);
    src.connect(bp);
    bp.connect(g);
    g.connect(this.master);
    src.start(t0);
    src.stop(t0 + dur + 0.02);
  }

  click() {
    this._tone({ freq: 720, freqEnd: 480, type: 'triangle', dur: 0.055, gain: 0.16, attack: 0.002 });
    this._noiseHit({ filterFreq: 2600, q: 3.0, dur: 0.022, gain: 0.08 });
  }

  dice() {
    // Realistic multi-bounce ivory die rattle inside wooden tray
    const taps = [0.0, 0.055, 0.11, 0.175, 0.25, 0.34, 0.43];
    taps.forEach((dt, idx) => {
      const fade = 1 - idx * 0.11;
      const woodFreq = 320 + ((idx * 73) % 180);
      this._noiseHit({
        filterFreq: 1200 + idx * 140,
        q: 2.6,
        start: dt,
        dur: 0.036,
        gain: 0.22 * fade,
      });
      this._tone({
        freq: woodFreq,
        freqEnd: woodFreq * 0.62,
        type: 'triangle',
        start: dt,
        dur: 0.042,
        gain: 0.16 * fade,
        attack: 0.002,
      });
    });
  }

  hop(stepIndex = 0) {
    // Crisp marimba/wooden-pawn tap climbing up a pleasant scale
    const scale = [523.25, 587.33, 659.25, 783.99, 880.0, 987.77];
    const base = scale[stepIndex % scale.length];
    this._tone({ freq: base * 0.92, freqEnd: base * 1.18, type: 'sine', dur: 0.075, gain: 0.24, attack: 0.003 });
    this._tone({ freq: base * 2, freqEnd: base * 1.5, type: 'triangle', dur: 0.04, gain: 0.09, attack: 0.002 });
    this._noiseHit({ filterFreq: 1900, q: 3.2, dur: 0.02, gain: 0.07 });
  }

  capture() {
    // Dramatic board slam + cut whoosh + metallic clash
    this._tone({ freq: 185, freqEnd: 46, type: 'sawtooth', dur: 0.24, gain: 0.34, attack: 0.004 });
    this._tone({ freq: 130, freqEnd: 40, type: 'sine', dur: 0.28, gain: 0.42, attack: 0.002 });
    this._noiseHit({ filterFreq: 750, q: 1.1, dur: 0.18, gain: 0.32 });
    this._tone({ freq: 620, freqEnd: 190, type: 'triangle', start: 0.03, dur: 0.19, gain: 0.22 });
  }

  safe() {
    // Shimmering safe-star celesta arpeggio
    [1046.5, 1318.51, 1567.98, 2093.0].forEach((f, i) => {
      this._tone({ freq: f, type: 'sine', start: i * 0.055, dur: 0.26, gain: 0.16, attack: 0.005 });
    });
  }

  sixBonus() {
    // Bright royal 6-roll chime
    [587.33, 739.99, 880.0, 1174.66].forEach((f, i) => {
      this._tone({ freq: f, type: 'triangle', start: i * 0.05, dur: 0.22, gain: 0.18, attack: 0.004 });
    });
  }

  finishToken() {
    // Crown/home finish triumphant cascade
    [523.25, 659.25, 783.99, 1046.5, 1318.51].forEach((f, i) => {
      this._tone({ freq: f, type: 'sine', start: i * 0.065, dur: 0.3, gain: 0.2, attack: 0.005 });
    });
  }

  turn() {
    // Gentle double-bell prompt
    this._tone({ freq: 659.25, type: 'sine', start: 0, dur: 0.13, gain: 0.12 });
    this._tone({ freq: 880.0, type: 'sine', start: 0.075, dur: 0.16, gain: 0.14 });
  }

  forfeit() {
    // Three 6s penalty descending tone
    [440, 349.23, 261.63].forEach((f, i) => {
      this._tone({ freq: f, type: 'triangle', start: i * 0.08, dur: 0.14, gain: 0.18 });
    });
  }

  win() {
    // Royal victory fanfare progression
    const notes = [
      { f: 523.25, t: 0.0, d: 0.18 },
      { f: 659.25, t: 0.12, d: 0.18 },
      { f: 783.99, t: 0.24, d: 0.18 },
      { f: 1046.5, t: 0.36, d: 0.48 },
      { f: 783.99, t: 0.56, d: 0.16 },
      { f: 1046.5, t: 0.70, d: 0.70 },
    ];
    notes.forEach((n) => {
      this._tone({ freq: n.f, type: 'triangle', start: n.t, dur: n.d, gain: 0.24 });
      this._tone({ freq: n.f * 0.5, type: 'sine', start: n.t, dur: n.d, gain: 0.16 });
    });
  }
}
