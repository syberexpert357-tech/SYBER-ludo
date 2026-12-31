// SYBER Ludo — True 3D WebGL Scene (Three.js 0.170.0)
// Real 3D beveled wood/gold board, lathe-sculpted glossy pawns, 3D stars & rotating crown,
// PMREM warm studio reflections, 60 FPS mobile optimization, and dedicated 3D rolling dice.

import * as THREE from '../vendor/three.module.min.js';
import {
  TRACK,
  START_OFFSETS,
  SAFE_CELLS,
  HOME_COLUMNS,
  BASE_POSITIONS,
  FINISH_POSITIONS,
  gridCellForProgress,
  absoluteCell,
} from './engine.js';
import { Anim3DController } from './anim3d.js';

export const PLAYER_PALETTE = [
  { name: 'Red', main: 0xe6243b, glow: 0xff5e73, hex: '#e6243b' },
  { name: 'Green', main: 0x16b853, glow: 0x4ade80, hex: '#16b853' },
  { name: 'Yellow', main: 0xf4b400, glow: 0xfde047, hex: '#f4b400' },
  { name: 'Blue', main: 0x1d84e8, glow: 0x60a5fa, hex: '#1d84e8' },
];

export const BOARD_THEMES = {
  royal: {
    label: 'Royal King',
    bgHex: 0x0b1c47,
    tableHex: 0x0e2559,
    woodA: '#5b2c14',
    woodB: '#331407',
    goldHex: 0xf5c443,
    tileHex: 0xfaf6ec,
    groutHex: 0x2b1309,
    yardPadHex: 0xfbf8f0,
  },
  luxury: {
    label: 'Luxury Gold',
    bgHex: 0x081714,
    tableHex: 0x0d2621,
    woodA: '#2a1f1b',
    woodB: '#120c0a',
    goldHex: 0xffd56b,
    tileHex: 0xf5efe2,
    groutHex: 0x16110e,
    yardPadHex: 0xf4ede0,
  },
  neon: {
    label: 'Syber Neon',
    bgHex: 0x0b0b24,
    tableHex: 0x13133b,
    woodA: '#1d2248',
    woodB: '#0c1028',
    goldHex: 0x38bdf8,
    tileHex: 0xeff6ff,
    groutHex: 0x080b1f,
    yardPadHex: 0xe8f1ff,
  },
};

function gridToWorld(col, row) {
  return new THREE.Vector3(col - 7.0, 0.08, row - 7.0);
}

function makeWoodTexture(colA, colB) {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 512;
  const ctx = c.getContext('2d');
  ctx.fillStyle = colA;
  ctx.fillRect(0, 0, 512, 512);
  for (let i = 0; i < 160; i++) {
    const y = (i / 160) * 512;
    ctx.strokeStyle = i % 3 === 0 ? colB : 'rgba(255, 195, 130, 0.09)';
    ctx.lineWidth = 1.5 + (i % 4);
    ctx.beginPath();
    ctx.moveTo(0, y);
    for (let x = 0; x <= 512; x += 32) {
      ctx.lineTo(x, y + Math.sin(x * 0.02 + i * 0.4) * 5);
    }
    ctx.stroke();
  }
  const tex = new THREE.CanvasTexture(c);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function makeTableTexture(hexInt) {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 512;
  const ctx = c.getContext('2d');
  const col = '#' + hexInt.toString(16).padStart(6, '0');
  ctx.fillStyle = col;
  ctx.fillRect(0, 0, 512, 512);
  const g = ctx.createRadialGradient(256, 256, 20, 256, 256, 320);
  g.addColorStop(0, 'rgba(255, 255, 255, 0.14)');
  g.addColorStop(0.65, 'rgba(0, 0, 0, 0.04)');
  g.addColorStop(1, 'rgba(0, 0, 0, 0.45)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 512, 512);
  ctx.strokeStyle = 'rgba(255, 215, 100, 0.055)';
  ctx.lineWidth = 1;
  for (let i = -512; i < 1024; i += 48) {
    ctx.beginPath();
    ctx.moveTo(i, 0);
    ctx.lineTo(i + 512, 512);
    ctx.stroke();
    ctx.beginPath();
    ctx.moveTo(i + 512, 0);
    ctx.lineTo(i, 512);
    ctx.stroke();
  }
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function makeContactShadowTex() {
  const c = document.createElement('canvas');
  c.width = 128;
  c.height = 128;
  const ctx = c.getContext('2d');
  const g = ctx.createRadialGradient(64, 64, 6, 64, 64, 60);
  g.addColorStop(0, 'rgba(0, 0, 0, 0.58)');
  g.addColorStop(0.55, 'rgba(0, 0, 0, 0.28)');
  g.addColorStop(1, 'rgba(0, 0, 0, 0.0)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 128, 128);
  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function createStudioEnvironment(renderer) {
  const pmrem = new THREE.PMREMGenerator(renderer);
  const envScene = new THREE.Scene();
  envScene.background = new THREE.Color(0x162447);

  const panelMat1 = new THREE.MeshBasicMaterial({ color: 0xfff5e0 });
  const panel1 = new THREE.Mesh(new THREE.PlaneGeometry(18, 18), panelMat1);
  panel1.position.set(0, 12, 0);
  panel1.rotation.x = Math.PI / 2;
  envScene.add(panel1);

  const panelMat2 = new THREE.MeshBasicMaterial({ color: 0xffd27a });
  const panel2 = new THREE.Mesh(new THREE.PlaneGeometry(14, 10), panelMat2);
  panel2.position.set(12, 6, 8);
  panel2.lookAt(0, 0, 0);
  envScene.add(panel2);

  const panelMat3 = new THREE.MeshBasicMaterial({ color: 0x7aa8ff });
  const panel3 = new THREE.Mesh(new THREE.PlaneGeometry(14, 10), panelMat3);
  panel3.position.set(-12, 6, -8);
  panel3.lookAt(0, 0, 0);
  envScene.add(panel3);

  const rt = pmrem.fromScene(envScene, 0.04);
  pmrem.dispose();
  return rt.texture;
}

function makeRoundedTileGeo(size = 0.91, depth = 0.14, r = 0.1, bevel = 0.03) {
  const half = size / 2 - bevel;
  const s = new THREE.Shape();
  s.moveTo(-half + r, -half);
  s.lineTo(half - r, -half);
  s.quadraticCurveTo(half, -half, half, -half + r);
  s.lineTo(half, half - r);
  s.quadraticCurveTo(half, half, half - r, half);
  s.lineTo(-half + r, half);
  s.quadraticCurveTo(-half, half, -half, half - r);
  s.lineTo(-half, -half + r);
  s.quadraticCurveTo(-half, -half, -half + r, -half);
  const geo = new THREE.ExtrudeGeometry(s, {
    depth,
    bevelEnabled: true,
    bevelThickness: bevel,
    bevelSize: bevel,
    bevelSegments: 2,
    curveSegments: 4,
  });
  geo.rotateX(-Math.PI / 2);
  return geo;
}

function makeStarGeo(outerR = 0.31, innerR = 0.14, depth = 0.04) {
  const s = new THREE.Shape();
  for (let i = 0; i < 10; i++) {
    const a = (i * Math.PI) / 5 - Math.PI / 2;
    const rad = i % 2 === 0 ? outerR : innerR;
    const x = Math.cos(a) * rad;
    const y = Math.sin(a) * rad;
    if (i === 0) s.moveTo(x, y);
    else s.lineTo(x, y);
  }
  s.closePath();
  const geo = new THREE.ExtrudeGeometry(s, {
    depth,
    bevelEnabled: true,
    bevelThickness: 0.015,
    bevelSize: 0.015,
    bevelSegments: 2,
  });
  geo.rotateX(-Math.PI / 2);
  return geo;
}

function makeChevronGeo(scale = 0.28, depth = 0.035) {
  const s = new THREE.Shape();
  s.moveTo(-0.5 * scale, 0.7 * scale);
  s.lineTo(0.8 * scale, 0);
  s.lineTo(-0.5 * scale, -0.7 * scale);
  s.lineTo(-0.15 * scale, 0);
  s.closePath();
  const geo = new THREE.ExtrudeGeometry(s, {
    depth,
    bevelEnabled: true,
    bevelThickness: 0.01,
    bevelSize: 0.01,
    bevelSegments: 1,
  });
  geo.rotateX(-Math.PI / 2);
  return geo;
}

function makePawnLatheGeo() {
  // Classic Ludo King 3D pawn profile (radius, y)
  const pts = [
    new THREE.Vector2(0.0, 0.0),
    new THREE.Vector2(0.35, 0.0),
    new THREE.Vector2(0.36, 0.06),
    new THREE.Vector2(0.31, 0.13),
    new THREE.Vector2(0.24, 0.16),
    new THREE.Vector2(0.21, 0.22),
    new THREE.Vector2(0.16, 0.38),
    new THREE.Vector2(0.125, 0.56),
    new THREE.Vector2(0.21, 0.62),
    new THREE.Vector2(0.175, 0.67),
    new THREE.Vector2(0.24, 0.78),
    new THREE.Vector2(0.26, 0.90),
    new THREE.Vector2(0.22, 1.02),
    new THREE.Vector2(0.11, 1.09),
    new THREE.Vector2(0.06, 1.13),
    new THREE.Vector2(0.0, 1.15),
  ];
  return new THREE.LatheGeometry(pts, 28);
}

export class LudoScene3D {
  constructor(container) {
    this.container = container;
    this.themeKey = 'royal';
    this.skinKey = 'classic';
    this.engine = null;
    this.animating = false;
    this.idleOrbit = true;
    this.onPawnPick = null;
    this._time = 0;
    this._paused = false;
    this._needsRender = true;
    this._lastRenderTs = -9999;
    this._lastRenderEndTs = -9999;

    this.scene = new THREE.Scene();
    this.camera = new THREE.PerspectiveCamera(36, 1, 0.5, 120);

    this.renderer = new THREE.WebGLRenderer({
      antialias: true,
      alpha: false,
      powerPreference: 'high-performance',
    });

    this.isSoftwareGL = (() => {
      try {
        const gl = this.renderer.getContext();
        const dbg = gl.getExtension('WEBGL_debug_renderer_info');
        const info = dbg ? gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER);
        return /swiftshader|llvmpipe|softpipe|mesa|software/i.test(String(info || ''));
      } catch {
        return false;
      }
    })();

    this._minFrameMs = this.isSoftwareGL ? 40 : 0;
    this.renderer.setPixelRatio(this.isSoftwareGL ? 1 : Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.shadowMap.enabled = true;
    this.renderer.shadowMap.type = this.isSoftwareGL ? THREE.PCFShadowMap : THREE.PCFSoftShadowMap;
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.15;
    container.appendChild(this.renderer.domElement);

    this.scene.environment = createStudioEnvironment(this.renderer);
    this.anim = new Anim3DController(this.scene, this.camera);

    this.boardGroup = new THREE.Group();
    this.scene.add(this.boardGroup);

    this.pawnGroups = [[], [], [], []];
    this.pawnTargets = [[], [], [], []];
    this.pawnGlowRings = [[], [], [], []];
    this.pawnBodies = [[], [], [], []];
    this.pawnCrowns = [[], [], [], []];
    this.legalSet = new Set();

    this.raycaster = new THREE.Raycaster();
    this.pointer = new THREE.Vector2();

    this._setupLights();
    this._buildBoard();
    this._buildCenterCrown();
    this._buildPawns();
    this.applyTheme('royal');
    this.resize();

    this._onResize = () => this.resize();
    window.addEventListener('resize', this._onResize);

    this._onPointerDown = (ev) => this._handlePointer(ev);
    this.renderer.domElement.addEventListener('pointerdown', this._onPointerDown);

    this._lastTs = performance.now();
    this._raf = requestAnimationFrame((ts) => this._loop(ts));
  }

  _setupLights() {
    this.hemi = new THREE.HemisphereLight(0xfff5e4, 0x16254a, 0.72);
    this.scene.add(this.hemi);

    this.keyLight = new THREE.DirectionalLight(0xfff4df, 2.05);
    this.keyLight.position.set(8, 19, 10);
    this.keyLight.castShadow = true;
    const shadowRes = this.isSoftwareGL ? 512 : 1024;
    this.keyLight.shadow.mapSize.set(shadowRes, shadowRes);
    this.keyLight.shadow.camera.near = 4;
    this.keyLight.shadow.camera.far = 42;
    const d = 11.5;
    this.keyLight.shadow.camera.left = -d;
    this.keyLight.shadow.camera.right = d;
    this.keyLight.shadow.camera.top = d;
    this.keyLight.shadow.camera.bottom = -d;
    this.keyLight.shadow.bias = -0.0005;
    this.scene.add(this.keyLight);

    this.fillLight = new THREE.DirectionalLight(0x88b4ff, 0.65);
    this.fillLight.position.set(-12, 9, -8);
    this.scene.add(this.fillLight);

    this.rimLight = new THREE.PointLight(0xffcb57, 1.4, 28, 1.2);
    this.rimLight.position.set(0, 7.5, -10.5);
    this.scene.add(this.rimLight);
  }

  _buildBoard() {
    const th = BOARD_THEMES[this.themeKey];

    // Table velvet floor
    this.tableMat = new THREE.MeshStandardMaterial({
      map: makeTableTexture(th.tableHex),
      roughness: 0.88,
      metalness: 0.05,
    });
    const table = new THREE.Mesh(new THREE.PlaneGeometry(68, 68), this.tableMat);
    table.rotation.x = -Math.PI / 2;
    table.position.y = -0.58;
    table.receiveShadow = true;
    this.scene.add(table);

    // Outer mahogany wood base & frame rails
    this.woodMat = new THREE.MeshStandardMaterial({
      map: makeWoodTexture(th.woodA, th.woodB),
      roughness: 0.34,
      metalness: 0.08,
    });
    this.goldMat = new THREE.MeshStandardMaterial({
      color: th.goldHex,
      metalness: 0.9,
      roughness: 0.2,
    });
    this.groutMat = new THREE.MeshStandardMaterial({
      color: th.groutHex,
      roughness: 0.68,
      metalness: 0.05,
    });

    const boardSlab = new THREE.Mesh(new THREE.BoxGeometry(15.2, 0.44, 15.2), this.groutMat);
    boardSlab.position.y = -0.22;
    boardSlab.receiveShadow = true;
    boardSlab.castShadow = true;
    this.boardGroup.add(boardSlab);

    const railConfigs = [
      { pos: [0, -0.08, -7.9], size: [16.7, 0.66, 0.82] },
      { pos: [0, -0.08, 7.9], size: [16.7, 0.66, 0.82] },
      { pos: [-7.9, -0.08, 0], size: [0.82, 0.66, 15.0] },
      { pos: [7.9, -0.08, 0], size: [0.82, 0.66, 15.0] },
    ];
    railConfigs.forEach((rc) => {
      const m = new THREE.Mesh(new THREE.BoxGeometry(...rc.size), this.woodMat);
      m.position.set(...rc.pos);
      m.castShadow = true;
      m.receiveShadow = true;
      this.boardGroup.add(m);
    });

    // Inner gold inlay bezel strip
    const rimSpecs = [
      { pos: [0, 0.255, -7.56], size: [15.2, 0.04, 0.1] },
      { pos: [0, 0.255, 7.56], size: [15.2, 0.04, 0.1] },
      { pos: [-7.56, 0.255, 0], size: [0.1, 0.04, 15.2] },
      { pos: [7.56, 0.255, 0], size: [0.1, 0.04, 15.2] },
    ];
    rimSpecs.forEach((rs) => {
      const m = new THREE.Mesh(new THREE.BoxGeometry(...rs.size), this.goldMat);
      m.position.set(...rs.pos);
      this.boardGroup.add(m);
    });

    // 4 Metallic corner brackets + dome rivets
    const cornerSigns = [[-1, -1], [1, -1], [1, 1], [-1, 1]];
    const rivetGeo = new THREE.SphereGeometry(0.065, 10, 8);
    cornerSigns.forEach(([sx, sz]) => {
      const plate = new THREE.Mesh(new THREE.BoxGeometry(1.15, 0.68, 1.15), this.goldMat);
      plate.position.set(sx * 7.82, -0.05, sz * 7.82);
      plate.castShadow = true;
      this.boardGroup.add(plate);
      [[-0.32, -0.32], [0.32, -0.32], [0.32, 0.32], [-0.32, 0.32]].forEach(([rx, rz]) => {
        const rv = new THREE.Mesh(rivetGeo, this.goldMat);
        rv.position.set(sx * 7.82 + rx, 0.31, sz * 7.82 + rz);
        this.boardGroup.add(rv);
      });
    });

    // Track tiles (52 beveled glossy tiles)
    const tileGeo = makeRoundedTileGeo(0.92, 0.1, 0.11, 0.028);
    this.ivoryTileMat = new THREE.MeshPhysicalMaterial({
      color: th.tileHex,
      roughness: 0.26,
      clearcoat: 0.75,
      clearcoatRoughness: 0.14,
    });
    const startMap = new Map();
    START_OFFSETS.forEach((off, p) => startMap.set(off, p));
    const starGeo = makeStarGeo(0.32, 0.14, 0.04);
    const whiteStarMat = new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.25, metalness: 0.1 });
    const chevronGeo = makeChevronGeo(0.28, 0.035);

    this.colorTileMats = PLAYER_PALETTE.map((pal) => new THREE.MeshPhysicalMaterial({
      color: pal.main,
      roughness: 0.22,
      clearcoat: 0.9,
      clearcoatRoughness: 0.1,
    }));

    TRACK.forEach(([col, row], idx) => {
      const startP = startMap.has(idx) ? startMap.get(idx) : -1;
      const mat = startP >= 0 ? this.colorTileMats[startP] : this.ivoryTileMat;
      const tile = new THREE.Mesh(tileGeo, mat);
      const wp = gridToWorld(col, row);
      tile.position.set(wp.x, -0.02, wp.z);
      tile.receiveShadow = true;
      this.boardGroup.add(tile);

      if (SAFE_CELLS.has(idx)) {
        const star = new THREE.Mesh(starGeo, startP >= 0 ? whiteStarMat : this.goldMat);
        star.position.set(wp.x, 0.095, wp.z);
        this.boardGroup.add(star);
      }
    });

    // Home-column entry chevrons (on cell index 50 -> 51)
    const entryCells = [
      { col: 0, row: 7, player: 0, rot: 0 },
      { col: 7, row: 0, player: 1, rot: -Math.PI / 2 },
      { col: 14, row: 7, player: 2, rot: Math.PI },
      { col: 7, row: 14, player: 3, rot: Math.PI / 2 },
    ];
    entryCells.forEach((ec) => {
      const wp = gridToWorld(ec.col, ec.row);
      const ch = new THREE.Mesh(chevronGeo, this.colorTileMats[ec.player]);
      ch.position.set(wp.x, 0.095, wp.z);
      ch.rotation.y = ec.rot;
      this.boardGroup.add(ch);
    });

    // Home stretch columns (4 x 5)
    HOME_COLUMNS.forEach((cols, p) => {
      cols.forEach(([col, row]) => {
        const wp = gridToWorld(col, row);
        const t = new THREE.Mesh(tileGeo, this.colorTileMats[p]);
        t.position.set(wp.x, -0.02, wp.z);
        t.receiveShadow = true;
        this.boardGroup.add(t);
      });
    });

    // 4 Home Yards (6x6 corners)
    const yardCenters = [
      [-4.5, -4.5], // Red
      [4.5, -4.5],  // Green
      [4.5, 4.5],   // Yellow
      [-4.5, 4.5],  // Blue
    ];
    this.yardPadMat = new THREE.MeshPhysicalMaterial({
      color: th.yardPadHex,
      roughness: 0.3,
      clearcoat: 0.55,
    });
    const pedGeo = new THREE.CylinderGeometry(0.45, 0.49, 0.07, 24);
    const pedRimGeo = new THREE.TorusGeometry(0.45, 0.036, 10, 28);
    pedRimGeo.rotateX(Math.PI / 2);

    yardCenters.forEach(([cx, cz], p) => {
      const baseBox = new THREE.Mesh(new THREE.BoxGeometry(5.88, 0.16, 5.88), this.colorTileMats[p]);
      baseBox.position.set(cx, 0.01, cz);
      baseBox.receiveShadow = true;
      baseBox.castShadow = true;
      this.boardGroup.add(baseBox);

      const innerPad = new THREE.Mesh(new THREE.BoxGeometry(4.18, 0.08, 4.18), this.yardPadMat);
      innerPad.position.set(cx, 0.075, cz);
      innerPad.receiveShadow = true;
      this.boardGroup.add(innerPad);

      const innerBorder = new THREE.Mesh(new THREE.BoxGeometry(4.32, 0.05, 4.32), this.goldMat);
      innerBorder.position.set(cx, 0.068, cz);
      this.boardGroup.add(innerBorder);

      BASE_POSITIONS[p].forEach(([col, row]) => {
        const wp = gridToWorld(col, row);
        const disc = new THREE.Mesh(pedGeo, this.colorTileMats[p]);
        disc.position.set(wp.x, 0.105, wp.z);
        disc.receiveShadow = true;
        this.boardGroup.add(disc);

        const rim = new THREE.Mesh(pedRimGeo, this.goldMat);
        rim.position.set(wp.x, 0.145, wp.z);
        this.boardGroup.add(rim);
      });
    });

    // Center 3x3 Home Medallion (4 triangles meeting at center)
    const triData = [
      { pts: [[-1.46, -1.46], [-1.46, 1.46], [0, 0]], player: 0 }, // Red left
      { pts: [[-1.46, -1.46], [1.46, -1.46], [0, 0]], player: 1 }, // Green top
      { pts: [[1.46, -1.46], [1.46, 1.46], [0, 0]], player: 2 },   // Yellow right
      { pts: [[-1.46, 1.46], [1.46, 1.46], [0, 0]], player: 3 },   // Blue bottom
    ];
    triData.forEach((td) => {
      const sh = new THREE.Shape();
      sh.moveTo(td.pts[0][0], -td.pts[0][1]);
      sh.lineTo(td.pts[1][0], -td.pts[1][1]);
      sh.lineTo(td.pts[2][0], -td.pts[2][1]);
      sh.closePath();
      const g = new THREE.ExtrudeGeometry(sh, {
        depth: 0.11,
        bevelEnabled: true,
        bevelThickness: 0.02,
        bevelSize: 0.02,
        bevelSegments: 2,
      });
      g.rotateX(-Math.PI / 2);
      const m = new THREE.Mesh(g, this.colorTileMats[td.player]);
      m.position.y = -0.01;
      m.receiveShadow = true;
      this.boardGroup.add(m);
    });
  }

  _buildCenterCrown() {
    this.crownGroup = new THREE.Group();
    this.crownGroup.position.set(0, 0.22, 0);

    const baseDisc = new THREE.Mesh(new THREE.CylinderGeometry(0.56, 0.64, 0.1, 24), this.goldMat);
    baseDisc.castShadow = true;
    this.crownGroup.add(baseDisc);

    const crownBand = new THREE.Mesh(new THREE.CylinderGeometry(0.46, 0.41, 0.24, 16), this.goldMat);
    crownBand.position.y = 0.17;
    crownBand.castShadow = true;
    this.crownGroup.add(crownBand);

    const tipGeo = new THREE.ConeGeometry(0.09, 0.26, 8);
    const jewelGeo = new THREE.SphereGeometry(0.06, 10, 8);
    const gemColors = [0xff2442, 0x1ee870, 0xffd54f, 0x3b9eff];

    for (let i = 0; i < 8; i++) {
      const a = (i * Math.PI * 2) / 8;
      const r = 0.4;
      const cone = new THREE.Mesh(tipGeo, this.goldMat);
      cone.position.set(Math.cos(a) * r, 0.38, Math.sin(a) * r);
      this.crownGroup.add(cone);

      const gemMat = new THREE.MeshPhysicalMaterial({
        color: gemColors[i % 4],
        emissive: gemColors[i % 4],
        emissiveIntensity: 0.35,
        roughness: 0.1,
        clearcoat: 1.0,
      });
      const gem = new THREE.Mesh(jewelGeo, gemMat);
      gem.position.set(Math.cos(a) * r, 0.52, Math.sin(a) * r);
      this.crownGroup.add(gem);
    }

    const orb = new THREE.Mesh(
      new THREE.SphereGeometry(0.18, 16, 12),
      new THREE.MeshPhysicalMaterial({ color: 0xffe066, roughness: 0.15, metalness: 0.7, clearcoat: 1 })
    );
    orb.position.y = 0.28;
    this.crownGroup.add(orb);

    this.boardGroup.add(this.crownGroup);
  }

  _buildPawns() {
    const pawnGeo = makePawnLatheGeo();
    const collarGeo = new THREE.TorusGeometry(0.18, 0.032, 10, 24);
    collarGeo.rotateX(Math.PI / 2);
    const ringGeo = new THREE.RingGeometry(0.41, 0.54, 28);
    ringGeo.rotateX(-Math.PI / 2);
    const hitGeo = new THREE.CylinderGeometry(0.44, 0.44, 1.3, 12);
    const hitMat = new THREE.MeshBasicMaterial({ visible: false });
    const shadowGeo = new THREE.PlaneGeometry(0.95, 0.95);
    shadowGeo.rotateX(-Math.PI / 2);
    const shadowMat = new THREE.MeshBasicMaterial({
      map: makeContactShadowTex(),
      transparent: true,
      depthWrite: false,
      opacity: 0.78,
    });
    const miniCrownGeo = new THREE.ConeGeometry(0.13, 0.18, 6);

    for (let p = 0; p < 4; p++) {
      const pal = PLAYER_PALETTE[p];
      const bodyMat = new THREE.MeshPhysicalMaterial({
        color: pal.main,
        roughness: 0.14,
        metalness: 0.05,
        clearcoat: 1.0,
        clearcoatRoughness: 0.08,
      });

      for (let t = 0; t < 4; t++) {
        const g = new THREE.Group();

        const shadowDisc = new THREE.Mesh(shadowGeo, shadowMat);
        shadowDisc.position.y = 0.012;
        g.add(shadowDisc);

        const body = new THREE.Mesh(pawnGeo, bodyMat);
        body.castShadow = true;
        body.receiveShadow = true;
        g.add(body);
        this.pawnBodies[p][t] = body;

        const collar = new THREE.Mesh(collarGeo, this.goldMat);
        collar.position.y = 0.625;
        g.add(collar);

        const crown = new THREE.Mesh(miniCrownGeo, this.goldMat);
        crown.position.y = 1.22;
        crown.visible = false;
        g.add(crown);
        this.pawnCrowns[p][t] = crown;

        const ringMat = new THREE.MeshBasicMaterial({
          color: 0xffe066,
          transparent: true,
          opacity: 0.95,
          side: THREE.DoubleSide,
          depthWrite: false,
        });
        const ring = new THREE.Mesh(ringGeo, ringMat);
        ring.position.y = 0.03;
        ring.visible = false;
        g.add(ring);
        this.pawnGlowRings[p][t] = ring;

        const hit = new THREE.Mesh(hitGeo, hitMat);
        hit.position.y = 0.65;
        hit.userData = { player: p, token: t };
        g.add(hit);
        this.pawnTargets[p][t] = hit;

        this.boardGroup.add(g);
        this.pawnGroups[p][t] = g;
      }
    }
  }

  applyTheme(key) {
    this.themeKey = BOARD_THEMES[key] ? key : 'royal';
    const th = BOARD_THEMES[this.themeKey];
    this.scene.background = new THREE.Color(th.bgHex);
    this.tableMat.map = makeTableTexture(th.tableHex);
    this.tableMat.needsUpdate = true;
    this.woodMat.map = makeWoodTexture(th.woodA, th.woodB);
    this.woodMat.needsUpdate = true;
    this.goldMat.color.setHex(th.goldHex);
    this.ivoryTileMat.color.setHex(th.tileHex);
    this.groutMat.color.setHex(th.groutHex);
    this.yardPadMat.color.setHex(th.yardPadHex);
  }

  applyTokenSkin(skin) {
    this.skinKey = skin || 'classic';
    for (let p = 0; p < 4; p++) {
      const pal = PLAYER_PALETTE[p];
      for (let t = 0; t < 4; t++) {
        const body = this.pawnBodies[p][t];
        const mat = body.material;
        this.pawnCrowns[p][t].visible = this.skinKey === 'crown';
        if (this.skinKey === 'crystal') {
          mat.color.setHex(pal.glow);
          mat.transparent = true;
          mat.opacity = 0.84;
          mat.roughness = 0.05;
          mat.clearcoat = 1.0;
          mat.emissive.setHex(pal.main);
          mat.emissiveIntensity = 0.16;
        } else if (this.skinKey === 'neon') {
          mat.color.setHex(pal.main);
          mat.transparent = false;
          mat.opacity = 1.0;
          mat.roughness = 0.18;
          mat.emissive.setHex(pal.glow);
          mat.emissiveIntensity = 0.45;
        } else {
          mat.color.setHex(pal.main);
          mat.transparent = false;
          mat.opacity = 1.0;
          mat.roughness = 0.14;
          mat.emissive.setHex(0x000000);
          mat.emissiveIntensity = 0.0;
        }
        mat.needsUpdate = true;
      }
    }
  }

  worldPosForToken(player, tokenIndex, progress, tokensState = null) {
    const [col, row] = gridCellForProgress(player, tokenIndex, progress);
    const wp = gridToWorld(col, row);
    wp.y = progress < 0 ? 0.145 : progress >= 56 ? 0.14 : 0.115;

    // Smart 2x2 fan-out when multiple tokens share a cell
    if (tokensState && progress >= 0 && progress < 56) {
      const cell = absoluteCell(player, progress);
      const group = [];
      for (let p = 0; p < 4; p++) {
        for (let t = 0; t < 4; t++) {
          const pr = tokensState[p][t];
          if (pr < 0 || pr >= 56) continue;
          const sameTrack = cell >= 0 && absoluteCell(p, pr) === cell;
          const sameHome = cell < 0 && p === player && pr === progress;
          if (sameTrack || sameHome) group.push([p, t]);
        }
      }
      if (group.length > 1) {
        const idx = group.findIndex(([gp, gt]) => gp === player && gt === tokenIndex);
        const offsets = [
          [-0.22, -0.22],
          [0.22, -0.22],
          [-0.22, 0.22],
          [0.22, 0.22],
        ];
        const o = offsets[idx % 4];
        wp.x += o[0];
        wp.z += o[1];
      }
    }
    return wp;
  }

  syncBoardFromEngine(engine, activeSeats = null) {
    this.engine = engine;
    const seats = activeSeats || engine.activeSeats;
    for (let p = 0; p < 4; p++) {
      for (let t = 0; t < 4; t++) {
        const g = this.pawnGroups[p][t];
        g.visible = seats[p];
        if (!seats[p]) continue;
        const pos = this.worldPosForToken(p, t, engine.tokens[p][t], engine.tokens);
        g.position.copy(pos);
        g.scale.setScalar(engine.tokens[p][t] >= 56 ? 0.72 : 1.0);
      }
    }
    this.setLegalHighlights(engine.turn, []);
  }

  setLegalHighlights(player, legalTokens = []) {
    this.legalSet.clear();
    for (let p = 0; p < 4; p++) {
      for (let t = 0; t < 4; t++) {
        const isLegal = p === player && legalTokens.includes(t);
        this.pawnGlowRings[p][t].visible = isLegal;
        if (isLegal) this.legalSet.add(`${p}:${t}`);
      }
    }
  }

  async playMoveAnimation(res, engineAfter, onHopSound) {
    const { player, token, fromProg, pathProgs, captures, landedSafe, finishedToken, playerWon } = res;
    const mesh = this.pawnGroups[player][token];
    const pts = [mesh.position.clone()];
    pathProgs.forEach((pr, idx) => {
      const isLast = idx === pathProgs.length - 1;
      const wp = this.worldPosForToken(player, token, pr, isLast ? engineAfter.tokens : null);
      pts.push(wp);
    });

    await this.anim.hopSequence(mesh, pts, (stepIdx) => {
      if (onHopSound) onHopSound(stepIdx, fromProg === -1 && stepIdx === 0);
    });

    if (captures && captures.length > 0) {
      for (const cap of captures) {
        const vMesh = this.pawnGroups[cap.player][cap.token];
        const fromPos = vMesh.position.clone();
        const toBase = this.worldPosForToken(cap.player, cap.token, -1, null);
        await this.anim.captureKnockback(vMesh, fromPos, toBase, PLAYER_PALETTE[cap.player].main);
      }
    } else if (landedSafe || finishedToken) {
      this.anim.safeSparkle(mesh.position.clone());
    }

    if (playerWon) {
      this.anim.winCelebration(new THREE.Vector3(0, 0.5, 0));
    }

    this.syncBoardFromEngine(engineAfter);
  }

  resize() {
    const w = Math.max(1, this.container.clientWidth || window.innerWidth);
    const h = Math.max(1, this.container.clientHeight || window.innerHeight);
    if (this.isSoftwareGL) {
      this.renderer.setPixelRatio(w >= 900 ? 0.75 : 1);
    } else {
      this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    }
    this.renderer.setSize(w, h, false);
    this.camera.aspect = w / h;
    this._needsRender = true;

    // Responsive 60FPS camera framing (Kimi mobile 390x844 + desktop 1280x720 zero-clip math):
    // Keep the full 16.8x16.8 board inside the middle viewport between top & bottom HUDs.
    const isPortrait = w / h < 0.85;
    this.camera.fov = isPortrait ? 38 : 34;
    this.camera.updateProjectionMatrix();

    const vFov = THREE.MathUtils.degToRad(this.camera.fov);
    const hFov = 2 * Math.atan(Math.tan(vFov / 2) * this.camera.aspect);
    const boardSpan = 17.6;
    const widthDist = (boardSpan * 0.52) / Math.tan(hFov / 2);
    const heightMarginFactor = isPortrait ? 1.56 : 1.38;
    const heightDist = (boardSpan * 0.45 * heightMarginFactor) / Math.tan(vFov / 2);
    const dist = Math.max(widthDist, heightDist, 23.0);

    const pitch = isPortrait ? THREE.MathUtils.degToRad(58) : THREE.MathUtils.degToRad(52);
    const basePos = new THREE.Vector3(0, Math.sin(pitch) * dist, Math.cos(pitch) * dist);
    this.camera.position.copy(basePos);
    this.camera.lookAt(0, -0.35, isPortrait ? 0.15 : 0.25);
    this.anim.setBaseCameraPos(basePos);
  }

  _handlePointer(ev) {
    if (!this.onPawnPick || this.legalSet.size === 0) return;
    const rect = this.renderer.domElement.getBoundingClientRect();
    this.pointer.x = ((ev.clientX - rect.left) / rect.width) * 2 - 1;
    this.pointer.y = -((ev.clientY - rect.top) / rect.height) * 2 + 1;
    this.raycaster.setFromCamera(this.pointer, this.camera);

    const targets = [];
    this.legalSet.forEach((key) => {
      const [p, t] = key.split(':').map(Number);
      targets.push(this.pawnTargets[p][t]);
    });
    const hits = this.raycaster.intersectObjects(targets, false);
    if (hits.length > 0) {
      const { player, token } = hits[0].object.userData;
      this.onPawnPick(player, token);
    }
  }

  _loop(ts) {
    const dt = Math.min(0.05, Math.max(0.001, (ts - this._lastTs) / 1000));
    this._lastTs = ts;
    this._time += dt;

    if (this.crownGroup) {
      this.crownGroup.rotation.y += dt * 0.85;
      this.crownGroup.position.y = 0.22 + Math.sin(this._time * 2.4) * 0.04;
    }

    if (this.idleOrbit) {
      this.boardGroup.rotation.y = Math.sin(this._time * 0.4) * 0.14;
    } else if (Math.abs(this.boardGroup.rotation.y) > 0.001) {
      this.boardGroup.rotation.y *= Math.pow(0.02, dt);
    }

    // Pulse legal pawn rings & hover bob
    this.legalSet.forEach((key) => {
      const [p, t] = key.split(':').map(Number);
      const ring = this.pawnGlowRings[p][t];
      const pulse = 1.0 + 0.18 * Math.sin(this._time * 7.0);
      ring.scale.set(pulse, 1, pulse);
      this.pawnBodies[p][t].position.y = 0.06 + Math.abs(Math.sin(this._time * 5.2 + t)) * 0.09;
    });
    // Reset non-highlighted pawn body hover cleanly
    for (let p = 0; p < 4; p++) {
      for (let t = 0; t < 4; t++) {
        if (!this.legalSet.has(`${p}:${t}`)) {
          this.pawnBodies[p][t].position.y = 0;
        }
      }
    }

    this.anim.update(dt);

    const modalEl = document.getElementById('modal-backdrop');
    const modalOpen = this._paused || (modalEl && !modalEl.classList.contains('hidden'));
    const hasFx =
      this.anim.activeAnims.length > 0 ||
      this.anim.particles.length > 0 ||
      this.anim.rings.length > 0;

    let shouldRender = this._needsRender;
    if (!shouldRender) {
      if (!this.isSoftwareGL) {
        shouldRender = !(modalOpen && !hasFx) || ts - this._lastRenderTs >= 180;
      } else {
        const minInterval = hasFx ? 45 : modalOpen ? 350 : 160;
        const minGap = hasFx ? 16 : modalOpen ? 160 : 90;
        shouldRender =
          ts - this._lastRenderTs >= minInterval &&
          performance.now() - this._lastRenderEndTs >= minGap;
      }
    }

    if (shouldRender) {
      this._needsRender = false;
      this._lastRenderTs = ts;
      this.renderer.render(this.scene, this.camera);
      this._lastRenderEndTs = performance.now();
    }
    this._raf = requestAnimationFrame((n) => this._loop(n));
  }

  setPaused(paused) {
    this._paused = !!paused;
    this._needsRender = true;
  }

  dispose() {
    cancelAnimationFrame(this._raf);
    window.removeEventListener('resize', this._onResize);
    this.renderer.domElement.removeEventListener('pointerdown', this._onPointerDown);
    this.renderer.dispose();
  }
}

// ---------- Dedicated 3D Rolling Dice Canvas (On-Demand Render) ----------
export class Dice3DWidget {
  constructor(canvas) {
    this.canvas = canvas;
    this.scene = new THREE.Scene();
    this.camera = new THREE.PerspectiveCamera(34, 1, 0.1, 30);
    this.camera.position.set(0, 0.65, 3.35);
    this.camera.lookAt(0, 0, 0);

    this.renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true });
    let isSw = false;
    try {
      const gl = this.renderer.getContext();
      const dbg = gl.getExtension('WEBGL_debug_renderer_info');
      const info = dbg ? gl.getParameter(dbg.UNMASKED_RENDERER_WEBGL) : gl.getParameter(gl.RENDERER);
      isSw = /swiftshader|llvmpipe|softpipe|mesa|software/i.test(String(info || ''));
    } catch {
      isSw = false;
    }
    this.renderer.setPixelRatio(isSw ? 1 : Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.setSize(canvas.width, canvas.height, false);
    this.renderer.toneMapping = THREE.ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.15;

    const hemi = new THREE.HemisphereLight(0xffffff, 0x20305a, 1.1);
    const key = new THREE.DirectionalLight(0xfff7e2, 2.0);
    key.position.set(2.5, 4.5, 4.0);
    const rim = new THREE.PointLight(0xffcf56, 1.3, 12);
    rim.position.set(-2.2, 2.2, -1.5);
    this.scene.add(hemi, key, rim);

    // 6-face dice materials (BoxGeometry face order: +X, -X, +Y, -Y, +Z, -Z)
    // Target faces aligned to camera (+Z): 1=+Z, 6=-Z, 2=+Y, 5=-Y, 3=+X, 4=-X
    const faces = [3, 4, 2, 5, 1, 6];
    this.materials = faces.map((n) => new THREE.MeshPhysicalMaterial({
      map: this._makeFaceTex(n),
      roughness: 0.18,
      metalness: 0.05,
      clearcoat: 1.0,
      clearcoatRoughness: 0.08,
    }));

    this.cube = new THREE.Mesh(new THREE.BoxGeometry(1.18, 1.18, 1.18), this.materials);
    this.scene.add(this.cube);

    this._rolling = false;
    this._t = 0;
    this._dur = 0.56;
    this._startRot = new THREE.Euler();
    this._targetRot = new THREE.Euler();
    this._resolveRoll = null;
    this._raf = 0;
    this._last = performance.now();

    this._loop = (ts) => {
      if (!this._rolling) {
        this._raf = 0;
        return;
      }
      const dt = Math.min(0.05, Math.max(0.001, (ts - this._last) / 1000));
      this._last = ts;
      this._t += dt;
      const u = Math.min(1, this._t / this._dur);
      const ease = 1 - Math.pow(1 - u, 3);
      this.cube.rotation.x = THREE.MathUtils.lerp(this._startRot.x, this._targetRot.x, ease);
      this.cube.rotation.y = THREE.MathUtils.lerp(this._startRot.y, this._targetRot.y, ease);
      this.cube.rotation.z = THREE.MathUtils.lerp(this._startRot.z, this._targetRot.z, ease);
      this.cube.position.y = Math.sin(u * Math.PI) * 0.55;
      this._renderNow();

      if (u >= 1) {
        this._rolling = false;
        this._raf = 0;
        this.cube.position.y = 0;
        this.cube.rotation.copy(this._targetRot);
        this._renderNow();
        if (this._resolveRoll) {
          const r = this._resolveRoll;
          this._resolveRoll = null;
          r();
        }
        return;
      }
      this._raf = requestAnimationFrame(this._loop);
    };

    this.setFace(6);
  }

  _renderNow() {
    this.renderer.render(this.scene, this.camera);
  }

  _makeFaceTex(num) {
    const c = document.createElement('canvas');
    c.width = 256;
    c.height = 256;
    const ctx = c.getContext('2d');
    const bg = ctx.createRadialGradient(110, 95, 20, 128, 128, 170);
    bg.addColorStop(0, '#ffffff');
    bg.addColorStop(0.75, '#f6efe0');
    bg.addColorStop(1, '#e1d4b7');
    ctx.fillStyle = bg;
    ctx.fillRect(0, 0, 256, 256);

    ctx.strokeStyle = '#d4a63a';
    ctx.lineWidth = 10;
    ctx.strokeRect(8, 8, 240, 240);

    const pipCoords = {
      1: [[128, 128]],
      2: [[72, 72], [184, 184]],
      3: [[72, 72], [128, 128], [184, 184]],
      4: [[72, 72], [184, 72], [72, 184], [184, 184]],
      5: [[72, 72], [184, 72], [128, 128], [72, 184], [184, 184]],
      6: [[72, 64], [184, 64], [72, 128], [184, 128], [72, 192], [184, 192]],
    }[num];

    const r = num === 1 ? 30 : 22;
    pipCoords.forEach(([x, y]) => {
      const pg = ctx.createRadialGradient(x - 4, y - 4, 2, x, y, r);
      if (num === 1) {
        pg.addColorStop(0, '#ff4d61');
        pg.addColorStop(1, '#b80f24');
      } else {
        pg.addColorStop(0, '#3a4258');
        pg.addColorStop(1, '#111626');
      }
      ctx.fillStyle = pg;
      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.fill();
    });

    const tex = new THREE.CanvasTexture(c);
    tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  _eulerForValue(v) {
    // Rotate cube so face v points toward +Z camera
    switch (v) {
      case 1: return new THREE.Euler(0.14, 0.14, 0);
      case 2: return new THREE.Euler(Math.PI / 2 + 0.14, 0.14, 0);
      case 3: return new THREE.Euler(0.14, -Math.PI / 2 + 0.14, 0);
      case 4: return new THREE.Euler(0.14, Math.PI / 2 + 0.14, 0);
      case 5: return new THREE.Euler(-Math.PI / 2 + 0.14, 0.14, 0);
      case 6: default: return new THREE.Euler(0.14, Math.PI + 0.14, 0);
    }
  }

  setFace(val) {
    const e = this._eulerForValue(val);
    this.cube.rotation.copy(e);
    this.cube.position.y = 0;
    this._renderNow();
  }

  rollTo(val) {
    return new Promise((resolve) => {
      if (this._resolveRoll) {
        this._resolveRoll();
        this._resolveRoll = null;
      }
      this._startRot.copy(this.cube.rotation);
      const base = this._eulerForValue(val);
      this._targetRot.set(
        base.x + Math.PI * 4,
        base.y + Math.PI * 6,
        base.z + Math.PI * 2
      );
      this._t = 0;
      this._rolling = true;
      this._resolveRoll = resolve;
      this._last = performance.now();
      if (!this._raf) {
        this._raf = requestAnimationFrame(this._loop);
      }
    });
  }

  dispose() {
    if (this._raf) cancelAnimationFrame(this._raf);
    this.renderer.dispose();
  }
}
