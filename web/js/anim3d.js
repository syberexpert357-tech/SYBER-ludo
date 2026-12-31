// SYBER Ludo — 3D Animation & Particle Juice Controller
// Smooth delta-timed RAF parabolic hops, squash-and-stretch, capture knockback,
// safe-star sparkle bursts, expanding shockwaves, and 3D crown victory confetti.

import * as THREE from '../vendor/three.module.min.js';

export class Anim3DController {
  constructor(scene, camera) {
    this.scene = scene;
    this.camera = camera;
    this.activeAnims = [];
    this.particles = [];
    this.rings = [];
    this.shakeTime = 0;
    this.shakeIntensity = 0;
    this.baseCamPos = new THREE.Vector3();

    this._sparkGeo = new THREE.OctahedronGeometry(0.11, 0);
    this._confettiGeo = new THREE.BoxGeometry(0.16, 0.02, 0.24);
    this._ringGeo = new THREE.RingGeometry(0.28, 0.42, 28);
    this._ringGeo.rotateX(-Math.PI / 2);
  }

  setBaseCameraPos(v) {
    this.baseCamPos.copy(v);
  }

  triggerShake(intensity = 0.22, dur = 0.32) {
    this.shakeIntensity = Math.max(this.shakeIntensity, intensity);
    this.shakeTime = Math.max(this.shakeTime, dur);
  }

  tween(duration, onUpdate) {
    return new Promise((resolve) => {
      this.activeAnims.push({
        t: 0,
        dur: Math.max(0.016, duration),
        onUpdate,
        resolve,
      });
    });
  }

  async hopSequence(mesh, points, onStep = null) {
    if (!points || points.length < 2) return;
    for (let i = 0; i < points.length - 1; i++) {
      const a = points[i];
      const b = points[i + 1];
      const dist = a.distanceTo(b);
      const lift = Math.min(1.05, Math.max(0.55, dist * 0.55));
      if (onStep) onStep(i);

      await this.tween(0.145, (u) => {
        const ease = u < 0.5 ? 2 * u * u : 1 - Math.pow(-2 * u + 2, 2) / 2;
        mesh.position.lerpVectors(a, b, ease);
        mesh.position.y += Math.sin(u * Math.PI) * lift;
        const stretch = 1 + Math.sin(u * Math.PI) * 0.16;
        mesh.scale.set(1 / Math.sqrt(stretch), stretch, 1 / Math.sqrt(stretch));
      });

      // Quick landing squash & ground ring ripple
      this.spawnRing(b, 0xffd54f, 0.9, 0.24);
      await this.tween(0.045, (u) => {
        const sq = 1 - Math.sin(u * Math.PI) * 0.16;
        mesh.scale.set(1.12 - 0.12 * u, sq, 1.12 - 0.12 * u);
      });
      mesh.scale.set(1, 1, 1);
    }
  }

  async captureKnockback(victimMesh, fromPos, toBasePos, colorHex) {
    this.spawnRing(fromPos, 0xff3b52, 2.1, 0.45);
    this.spawnBurst(fromPos, colorHex, 20, 4.4);
    this.triggerShake(0.28, 0.34);

    const midPeak = fromPos.clone().lerp(toBasePos, 0.5);
    midPeak.y += 3.6;

    await this.tween(0.56, (u) => {
      // Quadratic Bezier knockback arc + frantic spin
      const inv = 1 - u;
      victimMesh.position.set(
        inv * inv * fromPos.x + 2 * inv * u * midPeak.x + u * u * toBasePos.x,
        inv * inv * fromPos.y + 2 * inv * u * midPeak.y + u * u * toBasePos.y,
        inv * inv * fromPos.z + 2 * inv * u * midPeak.z + u * u * toBasePos.z
      );
      victimMesh.rotation.x = Math.sin(u * Math.PI) * 1.4;
      victimMesh.rotation.z = u * Math.PI * 4;
    });
    victimMesh.rotation.set(0, 0, 0);
    victimMesh.scale.set(1, 1, 1);
    this.spawnRing(toBasePos, colorHex, 1.0, 0.28);
  }

  safeSparkle(pos) {
    this.spawnRing(pos, 0xffe066, 1.7, 0.42);
    this.spawnBurst(pos, 0xffd54f, 18, 3.1, true);
  }

  spawnRing(pos, colorHex, endScale = 1.6, dur = 0.35) {
    const mat = new THREE.MeshBasicMaterial({
      color: colorHex,
      transparent: true,
      opacity: 0.9,
      side: THREE.DoubleSide,
      depthWrite: false,
    });
    const m = new THREE.Mesh(this._ringGeo, mat);
    m.position.set(pos.x, pos.y + 0.04, pos.z);
    m.scale.set(0.35, 1, 0.35);
    this.scene.add(m);
    this.rings.push({ mesh: m, mat, t: 0, dur, endScale });
  }

  spawnBurst(pos, colorHex, count = 18, speed = 3.5, upwardBias = false) {
    for (let i = 0; i < count; i++) {
      const mat = new THREE.MeshStandardMaterial({
        color: i % 3 === 0 ? 0xffffff : colorHex,
        emissive: colorHex,
        emissiveIntensity: 0.7,
        roughness: 0.2,
        metalness: 0.4,
      });
      const p = new THREE.Mesh(this._sparkGeo, mat);
      p.position.set(pos.x, pos.y + 0.4, pos.z);
      const ang = (Math.PI * 2 * i) / count + Math.random() * 0.4;
      const spd = (0.45 + Math.random() * 0.65) * speed;
      const vel = new THREE.Vector3(
        Math.cos(ang) * spd,
        (upwardBias ? 2.8 : 1.9) + Math.random() * 2.5,
        Math.sin(ang) * spd
      );
      this.scene.add(p);
      this.particles.push({ mesh: p, mat, vel, t: 0, dur: 0.65 + Math.random() * 0.35, confetti: false });
    }
  }

  winCelebration(centerPos = new THREE.Vector3(0, 0.5, 0)) {
    const colors = [0xff2e4c, 0x22c55e, 0xfacc15, 0x3b82f6, 0xf472b6, 0xffffff];
    for (let i = 0; i < 64; i++) {
      const c = colors[i % colors.length];
      const mat = new THREE.MeshStandardMaterial({
        color: c,
        emissive: c,
        emissiveIntensity: 0.35,
        roughness: 0.3,
        metalness: 0.2,
      });
      const p = new THREE.Mesh(this._confettiGeo, mat);
      p.position.set(
        centerPos.x + (Math.random() - 0.5) * 4.5,
        centerPos.y + 0.4,
        centerPos.z + (Math.random() - 0.5) * 4.5
      );
      const vel = new THREE.Vector3(
        (Math.random() - 0.5) * 6.5,
        5.5 + Math.random() * 4.5,
        (Math.random() - 0.5) * 6.5
      );
      this.scene.add(p);
      this.particles.push({
        mesh: p,
        mat,
        vel,
        t: 0,
        dur: 1.9 + Math.random() * 0.9,
        confetti: true,
        spin: new THREE.Vector3(Math.random() * 8, Math.random() * 8, Math.random() * 8),
      });
    }
  }

  update(dt) {
    // 1. Tweens
    for (let i = this.activeAnims.length - 1; i >= 0; i--) {
      const a = this.activeAnims[i];
      a.t += dt;
      const u = Math.min(1, a.t / a.dur);
      a.onUpdate(u);
      if (u >= 1) {
        this.activeAnims.splice(i, 1);
        a.resolve();
      }
    }

    // 2. Expanding Rings
    for (let i = this.rings.length - 1; i >= 0; i--) {
      const r = this.rings[i];
      r.t += dt;
      const u = Math.min(1, r.t / r.dur);
      const sc = 0.35 + (r.endScale - 0.35) * (1 - Math.pow(1 - u, 2));
      r.mesh.scale.set(sc, 1, sc);
      r.mat.opacity = (1 - u) * 0.9;
      if (u >= 1) {
        this.scene.remove(r.mesh);
        r.mat.dispose();
        this.rings.splice(i, 1);
      }
    }

    // 3. Particles & Confetti
    for (let i = this.particles.length - 1; i >= 0; i--) {
      const p = this.particles[i];
      p.t += dt;
      const u = Math.min(1, p.t / p.dur);
      p.vel.y -= (p.confetti ? 7.5 : 11.5) * dt;
      p.mesh.position.addScaledVector(p.vel, dt);
      if (p.confetti && p.spin) {
        p.mesh.rotation.x += p.spin.x * dt;
        p.mesh.rotation.y += p.spin.y * dt;
        p.mesh.rotation.z += p.spin.z * dt;
      } else {
        p.mesh.rotation.y += 6 * dt;
      }
      const sc = p.confetti ? (u > 0.75 ? (1 - u) * 4 : 1) : 1 - u;
      p.mesh.scale.setScalar(Math.max(0.01, sc));
      if (u >= 1 || p.mesh.position.y < -1.0) {
        this.scene.remove(p.mesh);
        p.mat.dispose();
        this.particles.splice(i, 1);
      }
    }

    // 4. Impact Camera Shake
    if (this.shakeTime > 0 && this.camera) {
      this.shakeTime -= dt;
      const decay = Math.max(0, this.shakeTime * 3);
      const mag = this.shakeIntensity * Math.min(1, decay);
      this.camera.position.set(
        this.baseCamPos.x + (Math.random() - 0.5) * mag,
        this.baseCamPos.y + (Math.random() - 0.5) * mag * 0.6,
        this.baseCamPos.z + (Math.random() - 0.5) * mag
      );
      if (this.shakeTime <= 0) {
        this.shakeIntensity = 0;
        this.camera.position.copy(this.baseCamPos);
      }
    }
  }
}
