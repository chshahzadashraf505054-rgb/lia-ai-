import * as THREE from 'three';
import { EffectComposer } from './EffectComposer.js';
import { RenderPass } from './RenderPass.js';
import { UnrealBloomPass } from './UnrealBloomPass.js';
import { ShaderPass } from './ShaderPass.js';
import { OutputPass } from './OutputPass.js';

const GLYPHS = ['{', '}', '<', '>', '/', '=', ';', '(', ')', '0', '1', '#', '$', '*', '&', '%'];

const VignetteChromaShader = {
  uniforms: {
    tDiffuse: { value: null },
    uChroma: { value: 0.0022 },
    uVignette: { value: 0.38 },
    uFlash: { value: 0.0 }
  },
  vertexShader: `
    varying vec2 vUv;
    void main() {
      vUv = uv;
      gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
    }
  `,
  fragmentShader: `
    uniform sampler2D tDiffuse;
    uniform float uChroma;
    uniform float uVignette;
    uniform float uFlash;
    varying vec2 vUv;
    void main() {
      vec2 dir = vUv - vec2(0.5);
      float dist = length(dir);
      vec2 off = dir * uChroma * (0.5 + dist);
      float r = texture2D(tDiffuse, vUv + off).r;
      float g = texture2D(tDiffuse, vUv).g;
      float b = texture2D(tDiffuse, vUv - off).b;
      vec3 col = vec3(r, g, b);
      float vig = smoothstep(0.95, 0.28, dist);
      col *= mix(1.0 - uVignette, 1.0, vig);
      col = mix(col, vec3(1.0), clamp(uFlash, 0.0, 0.85));
      gl_FragColor = vec4(col, 1.0);
    }
  `
};

let renderer, scene, camera, composer, bloomPass, postPass;
let rafId = 0;
let initialized = false;
let disposed = false;
let isPaused = false;
let dirty = true;

let theme = {
  background: '#06050E',
  backgroundTop: '#15113A',
  accent: '#FFB547',
  accentSecondary: '#FF8A3D',
  lotus: '#FF6FAE',
  lagoon: '#3FE0D0',
  textPrimary: '#EEE9FF',
  surface: '#17143A',
  reducedMotion: false,
  lowRam: false
};

let state = {
  stageIndex: 0,
  progress: 0,
  power: 0.3,
  sectionsCount: 0,
  log: [],
  failed: false
};

// Scene objects
let backdropMat, floorMat, coreGroup, coreMat, wireIco, gyroRings = [], haloSprite;
let glyphPoints, glyphPositions, glyphVelocities, glyphAngles;
let beamPool = [], shockwaves = [];
let slabs = [];
let stageNodes = [], arcMat;
let logCards = [];
let dustPoints;
let ripples = new Array(6).fill(null).map(() => ({ center: new THREE.Vector2(), time: -10 }));
let rippleCursor = 0;

let clock = new THREE.Clock();
let elapsed = 0;
let flyInT = 0;
let kickIntensity = 0;
let dragOffset = new THREE.Vector2(0, 0);
let tiltOffset = new THREE.Vector2(0, 0);
let revealMode = false;
let revealT = 0;
let lastPointer = null;

function c(hex) {
  return new THREE.Color(hex);
}

function createGlowTexture(innerHex, outerHex) {
  const cv = document.createElement('canvas');
  cv.width = 128;
  cv.height = 128;
  const ctx = cv.getContext('2d');
  const grad = ctx.createRadialGradient(64, 64, 2, 64, 64, 62);
  grad.addColorStop(0, '#FFFFFF');
  grad.addColorStop(0.28, innerHex);
  grad.addColorStop(0.65, outerHex);
  grad.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, 128, 128);
  const tex = new THREE.CanvasTexture(cv);
  tex.needsUpdate = true;
  return tex;
}

function createGlyphAtlasTexture() {
  const cv = document.createElement('canvas');
  cv.width = 512;
  cv.height = 512;
  const ctx = cv.getContext('2d');
  ctx.clearRect(0, 0, 512, 512);
  ctx.font = 'bold 72px monospace';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.fillStyle = '#FFFFFF';
  for (let i = 0; i < 16; i++) {
    const col = i % 4;
    const row = Math.floor(i / 4);
    ctx.fillText(GLYPHS[i], col * 128 + 64, row * 128 + 64);
  }
  const tex = new THREE.CanvasTexture(cv);
  tex.needsUpdate = true;
  return tex;
}

function createTextLabelTexture(text, bgHex, textHex, borderHex) {
  const cv = document.createElement('canvas');
  cv.width = 512;
  cv.height = 128;
  const ctx = cv.getContext('2d');
  ctx.clearRect(0, 0, 512, 128);
  ctx.fillStyle = bgHex;
  ctx.strokeStyle = borderHex;
  ctx.lineWidth = 4;
  ctx.beginPath();
  ctx.roundRect(8, 12, 496, 104, 24);
  ctx.fill();
  ctx.stroke();
  ctx.font = '600 30px sans-serif';
  ctx.fillStyle = textHex;
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  const label = (text || '').slice(0, 28);
  ctx.fillText(label, 256, 64);
  const tex = new THREE.CanvasTexture(cv);
  tex.needsUpdate = true;
  return tex;
}

function buildScene() {
  scene = new THREE.Scene();
  const w = window.innerWidth || 360;
  const h = window.innerHeight || 640;

  camera = new THREE.PerspectiveCamera(56, w / h, 0.1, 160);
  camera.position.set(0, 5.2, 15.0);

  const canvas = document.getElementById('forge-canvas');
  renderer = new THREE.WebGLRenderer({
    canvas,
    antialias: !theme.lowRam,
    powerPreference: 'high-performance',
    alpha: false
  });
  const maxPr = theme.lowRam ? 1.5 : 2.0;
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, maxPr));
  renderer.setSize(w, h, false);
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;

  // Backdrop Sphere (gradient + nebula + stars)
  backdropMat = new THREE.ShaderMaterial({
    side: THREE.BackSide,
    depthWrite: false,
    uniforms: {
      uBottom: { value: c(theme.background) },
      uTop: { value: c(theme.backgroundTop) },
      uAccent: { value: c(theme.accent) },
      uLotus: { value: c(theme.lotus) },
      uTime: { value: 0 }
    },
    vertexShader: `
      varying vec3 vPos;
      void main() {
        vPos = normalize(position);
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }
    `,
    fragmentShader: `
      uniform vec3 uBottom;
      uniform vec3 uTop;
      uniform vec3 uAccent;
      uniform vec3 uLotus;
      uniform float uTime;
      varying vec3 vPos;
      float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
      void main() {
        float h = clamp(vPos.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(uBottom, uTop, smoothstep(0.1, 0.9, h));
        float neb = sin(vPos.x * 3.0 + uTime * 0.12) * cos(vPos.z * 3.0 - uTime * 0.1);
        col += uLotus * max(0.0, neb) * 0.06;
        vec2 starUv = floor(vPos.xz * 90.0 + vPos.y * 45.0);
        float s = step(0.992, hash(starUv));
        col += uAccent * s * 0.55;
        gl_FragColor = vec4(col, 1.0);
      }
    `
  });
  scene.add(new THREE.Mesh(new THREE.SphereGeometry(65, 24, 24), backdropMat));

  // Floor Grid Shader with up to 6 ripples
  floorMat = new THREE.ShaderMaterial({
    transparent: true,
    depthWrite: false,
    uniforms: {
      uAccent: { value: c(theme.accent) },
      uLagoon: { value: c(theme.lagoon) },
      uTime: { value: 0 },
      uRipples: { value: ripples.map(() => new THREE.Vector3(0, 0, -10)) }
    },
    vertexShader: `
      varying vec2 vWorld;
      void main() {
        vec4 wp = modelMatrix * vec4(position, 1.0);
        vWorld = wp.xz;
        gl_Position = projectionMatrix * viewMatrix * wp;
      }
    `,
    fragmentShader: `
      uniform vec3 uAccent;
      uniform vec3 uLagoon;
      uniform float uTime;
      uniform vec3 uRipples[6];
      varying vec2 vWorld;
      void main() {
        vec2 grid = abs(fract(vWorld * 0.7 - 0.5) - 0.5) / fwidth(vWorld * 0.7);
        float line = 1.0 - min(min(grid.x, grid.y), 1.0);
        float dist = length(vWorld);
        float fade = exp(-dist * 0.14);
        float rippleEnergy = 0.0;
        for (int i = 0; i < 6; i++) {
          float age = uTime - uRipples[i].z;
          if (age > 0.0 && age < 2.2) {
            float d = abs(length(vWorld - uRipples[i].xy) - age * 4.5);
            rippleEnergy += exp(-d * 3.0) * (1.0 - age / 2.2);
          }
        }
        vec3 col = mix(uAccent * 0.55, uLagoon, clamp(rippleEnergy, 0.0, 1.0));
        float alpha = (line * 0.34 + rippleEnergy * 0.55) * fade;
        gl_FragColor = vec4(col, clamp(alpha, 0.0, 0.85));
      }
    `
  });
  const floor = new THREE.Mesh(new THREE.PlaneGeometry(36, 36), floorMat);
  floor.rotation.x = -Math.PI / 2;
  floor.position.y = -2.4;
  scene.add(floor);

  // Reactor Core Group
  coreGroup = new THREE.Group();
  scene.add(coreGroup);

  coreMat = new THREE.ShaderMaterial({
    uniforms: {
      uCore: { value: c(theme.accent) },
      uRim: { value: c(theme.lotus) },
      uPower: { value: 0.4 },
      uTime: { value: 0 }
    },
    vertexShader: `
      varying vec3 vNormal;
      varying vec3 vView;
      void main() {
        vec4 mv = modelViewMatrix * vec4(position, 1.0);
        vNormal = normalize(normalMatrix * normal);
        vView = normalize(-mv.xyz);
        gl_Position = projectionMatrix * mv;
      }
    `,
    fragmentShader: `
      uniform vec3 uCore;
      uniform vec3 uRim;
      uniform float uPower;
      uniform float uTime;
      varying vec3 vNormal;
      varying vec3 vView;
      void main() {
        float fresnel = pow(1.0 - max(dot(vNormal, vView), 0.0), 2.4);
        float pulse = 0.85 + 0.15 * sin(uTime * 3.2);
        vec3 col = mix(uCore * 0.55, uRim, fresnel) * (0.8 + uPower * 0.8) * pulse;
        col += vec3(1.0, 0.95, 0.85) * fresnel * 0.45;
        gl_FragColor = vec4(col, 1.0);
      }
    `
  });
  coreGroup.add(new THREE.Mesh(new THREE.SphereGeometry(0.95, 36, 36), coreMat));

  wireIco = new THREE.Mesh(
    new THREE.IcosahedronGeometry(1.32, 1),
    new THREE.MeshBasicMaterial({ color: c(theme.accent), wireframe: true, transparent: true, opacity: 0.45 })
  );
  coreGroup.add(wireIco);

  const ringColors = [theme.accent, theme.lotus, theme.lagoon];
  for (let i = 0; i < 3; i++) {
    const ring = new THREE.Mesh(
      new THREE.TorusGeometry(1.65 + i * 0.28, 0.024, 12, 72),
      new THREE.MeshBasicMaterial({ color: c(ringColors[i]), transparent: true, opacity: 0.72 })
    );
    ring.rotation.set(i * 0.9, i * 1.1, 0);
    coreGroup.add(ring);
    gyroRings.push(ring);
  }

  haloSprite = new THREE.Sprite(
    new THREE.SpriteMaterial({
      map: createGlowTexture(theme.accent, theme.lotus),
      transparent: true,
      opacity: 0.65,
      blending: THREE.AdditiveBlending,
      depthWrite: false
    })
  );
  haloSprite.scale.set(5.4, 5.4, 1);
  coreGroup.add(haloSprite);

  // 1800 Glyph Particles spiraling into core
  const count = theme.lowRam ? 900 : 1800;
  glyphPositions = new Float32Array(count * 3);
  glyphVelocities = new Float32Array(count);
  glyphAngles = new Float32Array(count);
  const glyphIndices = new Float32Array(count);
  for (let i = 0; i < count; i++) {
    const r = 2.5 + Math.random() * 7.5;
    const a = Math.random() * Math.PI * 2;
    glyphAngles[i] = a;
    glyphVelocities[i] = 0.6 + Math.random() * 1.4;
    glyphIndices[i] = i % 16;
    glyphPositions[i * 3] = Math.cos(a) * r;
    glyphPositions[i * 3 + 1] = (Math.random() - 0.5) * 4.2;
    glyphPositions[i * 3 + 2] = Math.sin(a) * r;
  }
  const glyphGeo = new THREE.BufferGeometry();
  glyphGeo.setAttribute('position', new THREE.BufferAttribute(glyphPositions, 3));
  glyphGeo.setAttribute('aGlyph', new THREE.BufferAttribute(glyphIndices, 1));
  const glyphMat = new THREE.ShaderMaterial({
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
    uniforms: {
      uAtlas: { value: createGlyphAtlasTexture() },
      uAccent: { value: c(theme.accent) },
      uLagoon: { value: c(theme.lagoon) }
    },
    vertexShader: `
      attribute float aGlyph;
      varying float vGlyph;
      varying float vDist;
      void main() {
        vGlyph = aGlyph;
        vec4 mv = modelViewMatrix * vec4(position, 1.0);
        vDist = length(position);
        gl_PointSize = clamp(28.0 / max(1.0, -mv.z), 4.0, 22.0);
        gl_Position = projectionMatrix * mv;
      }
    `,
    fragmentShader: `
      uniform sampler2D uAtlas;
      uniform vec3 uAccent;
      uniform vec3 uLagoon;
      varying float vGlyph;
      varying float vDist;
      void main() {
        float colIdx = mod(vGlyph, 4.0);
        float rowIdx = floor(vGlyph / 4.0);
        vec2 uv = (vec2(colIdx, 3.0 - rowIdx) + gl_PointCoord) * 0.25;
        float a = texture2D(uAtlas, uv).a;
        if (a < 0.08) discard;
        vec3 col = mix(uAccent, uLagoon, clamp(vDist / 9.0, 0.0, 1.0));
        gl_FragColor = vec4(col, a * 0.72);
      }
    `
  });
  glyphPoints = new THREE.Points(glyphGeo, glyphMat);
  scene.add(glyphPoints);

  // 22 Pooled Data Beams
  for (let i = 0; i < 22; i++) {
    const beam = new THREE.Mesh(
      new THREE.CylinderGeometry(0.015, 0.015, 2.2, 6),
      new THREE.MeshBasicMaterial({
        color: i % 2 === 0 ? c(theme.accent) : c(theme.lagoon),
        transparent: true,
        opacity: 0,
        blending: THREE.AdditiveBlending
      })
    );
    beam.visible = false;
    scene.add(beam);
    beamPool.push({ mesh: beam, life: 0, angle: (i / 22) * Math.PI * 2 });
  }

  // 4 Pooled Shockwave Sprites
  const shockTex = createGlowTexture(theme.lagoon, theme.accent);
  for (let i = 0; i < 4; i++) {
    const sp = new THREE.Sprite(
      new THREE.SpriteMaterial({
        map: shockTex,
        transparent: true,
        opacity: 0,
        blending: THREE.AdditiveBlending,
        depthWrite: false
      })
    );
    sp.visible = false;
    scene.add(sp);
    shockwaves.push({ sprite: sp, age: 10 });
  }

  // Up to 10 Glass Slabs (rounded-rect SDF shader)
  for (let i = 0; i < 10; i++) {
    const slabMat = new THREE.ShaderMaterial({
      transparent: true,
      side: THREE.DoubleSide,
      uniforms: {
        uColor: { value: c(theme.surface) },
        uBorder: { value: c(theme.accent) },
        uAge: { value: 0 },
        uStyled: { value: 0 },
        uShimmer: { value: 0 },
        uIsFirst: { value: i === 0 ? 1 : 0 }
      },
      vertexShader: `
        varying vec2 vUv;
        void main() {
          vUv = uv;
          gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
        }
      `,
      fragmentShader: `
        uniform vec3 uColor;
        uniform vec3 uBorder;
        uniform float uAge;
        uniform float uStyled;
        uniform float uShimmer;
        uniform float uIsFirst;
        varying vec2 vUv;
        float sdRoundBox(vec2 p, vec2 b, float r) {
          vec2 q = abs(p) - b + r;
          return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
        }
        void main() {
          vec2 p = vUv - 0.5;
          float d = sdRoundBox(p, vec2(0.46, 0.45), 0.06);
          if (d > 0.0) discard;
          float rim = smoothstep(-0.025, 0.0, d);
          float scan = exp(-abs(vUv.y - fract(uAge * 1.1)) * 28.0);
          vec3 col = uColor * 1.15;
          if (uStyled > 0.5) {
            float bar1 = step(0.68, vUv.y) * step(vUv.y, 0.74) * step(0.14, vUv.x) * step(vUv.x, 0.75);
            float bar2 = step(0.52, vUv.y) * step(vUv.y, 0.58) * step(0.14, vUv.x) * step(vUv.x, 0.58);
            col += uBorder * (bar1 + bar2) * 0.35;
          }
          if (uIsFirst > 0.5 && vUv.y > 0.84) {
            float dots = step(length(vUv - vec2(0.16, 0.90)), 0.022)
                       + step(length(vUv - vec2(0.23, 0.90)), 0.022)
                       + step(length(vUv - vec2(0.30, 0.90)), 0.022);
            col += uBorder * dots * 0.7;
          }
          if (uShimmer > 0.5) {
            col += vec3(0.95, 0.92, 1.0) * max(0.0, sin((vUv.x + vUv.y) * 9.0 - uAge * 4.0)) * 0.14;
          }
          col = mix(col, uBorder, rim * 0.75);
          col += uBorder * scan * 0.45;
          gl_FragColor = vec4(col, clamp(min(uAge * 2.0, 0.82), 0.0, 0.88));
        }
      `
    });
    const slab = new THREE.Mesh(new THREE.PlaneGeometry(1.5, 1.05), slabMat);
    const angle = (i / 10) * Math.PI * 2;
    slab.position.set(Math.cos(angle) * 3.4, (i % 3 - 1) * 0.85, Math.sin(angle) * 3.4);
    slab.lookAt(0, slab.position.y * 0.4, 0);
    slab.visible = false;
    scene.add(slab);
    slabs.push({ mesh: slab, mat: slabMat, basePos: slab.position.clone(), active: false });
  }

  // Ring of 6 Stage Nodes + Energy Arc
  arcMat = new THREE.ShaderMaterial({
    transparent: true,
    uniforms: {
      uAccent: { value: c(theme.accent) },
      uProgress: { value: 0.1 }
    },
    vertexShader: `
      varying vec2 vUv;
      void main() {
        vUv = uv;
        gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
      }
    `,
    fragmentShader: `
      uniform vec3 uAccent;
      uniform float uProgress;
      varying vec2 vUv;
      void main() {
        float active = step(vUv.x, uProgress);
        gl_FragColor = vec4(uAccent, 0.15 + active * 0.75);
      }
    `
  });
  const stageRing = new THREE.Mesh(new THREE.RingGeometry(4.35, 4.42, 64), arcMat);
  stageRing.rotation.x = -Math.PI / 2;
  stageRing.position.y = -1.9;
  scene.add(stageRing);

  const stageNames = ['Conceiving', 'Structure', 'Styling', 'Visuals', 'Motion', 'Polish'];
  for (let i = 0; i < 6; i++) {
    const a = (i / 6) * Math.PI * 2 - Math.PI / 2;
    const node = new THREE.Mesh(
      new THREE.SphereGeometry(0.14, 16, 16),
      new THREE.MeshBasicMaterial({ color: c(theme.accent), transparent: true, opacity: 0.35 })
    );
    node.position.set(Math.cos(a) * 4.38, -1.86, Math.sin(a) * 4.38);
    scene.add(node);
    const labelSprite = new THREE.Sprite(
      new THREE.SpriteMaterial({
        map: createTextLabelTexture(stageNames[i], 'rgba(23,20,58,0.8)', theme.textPrimary, theme.accent),
        transparent: true,
        opacity: 0.5
      })
    );
    labelSprite.position.set(Math.cos(a) * 4.85, -1.55, Math.sin(a) * 4.85);
    labelSprite.scale.set(1.15, 0.3, 1);
    scene.add(labelSprite);
    stageNodes.push({ node, label: labelSprite });
  }

  // Up to 4 floating log cards
  for (let i = 0; i < 4; i++) {
    const sp = new THREE.Sprite(
      new THREE.SpriteMaterial({
        map: createTextLabelTexture('', 'rgba(23,20,58,0.75)', theme.textPrimary, theme.lagoon),
        transparent: true,
        opacity: 0
      })
    );
    sp.position.set((i % 2 === 0 ? -1 : 1) * 3.1, 1.4 + i * 0.55, -1.5);
    sp.scale.set(2.3, 0.58, 1);
    scene.add(sp);
    logCards.push({ sprite: sp, lastText: '' });
  }

  // Ambient dust
  const dustCount = 240;
  const dustPos = new Float32Array(dustCount * 3);
  for (let i = 0; i < dustCount; i++) {
    dustPos[i * 3] = (Math.random() - 0.5) * 18;
    dustPos[i * 3 + 1] = (Math.random() - 0.5) * 10;
    dustPos[i * 3 + 2] = (Math.random() - 0.5) * 18;
  }
  const dustGeo = new THREE.BufferGeometry();
  dustGeo.setAttribute('position', new THREE.BufferAttribute(dustPos, 3));
  dustPoints = new THREE.Points(
    dustGeo,
    new THREE.PointsMaterial({ color: c(theme.textPrimary), size: 0.05, transparent: true, opacity: 0.35 })
  );
  scene.add(dustPoints);

  // Post-processing: Half-res UnrealBloomPass -> Vignette/Chroma -> OutputPass
  composer = new EffectComposer(renderer);
  composer.addPass(new RenderPass(scene, camera));
  bloomPass = new UnrealBloomPass(
    new THREE.Vector2(Math.max(1, Math.floor(w / 2)), Math.max(1, Math.floor(h / 2))),
    0.34,
    0.42,
    0.55
  );
  composer.addPass(bloomPass);
  postPass = new ShaderPass(VignetteChromaShader);
  composer.addPass(postPass);
  composer.addPass(new OutputPass());
}

function triggerPulse(x = 0, z = 0) {
  ripples[rippleCursor] = { center: new THREE.Vector2(x, z), time: elapsed };
  rippleCursor = (rippleCursor + 1) % 6;
  const sw = shockwaves.find(s => s.age > 1.8) || shockwaves[0];
  if (sw) {
    sw.age = 0;
    sw.sprite.visible = true;
    sw.sprite.scale.set(1, 1, 1);
  }
}

function renderFrame() {
  if (disposed || !initialized) return;
  if (!theme.reducedMotion && !isPaused) {
    rafId = requestAnimationFrame(renderFrame);
  }
  if (isPaused || (theme.reducedMotion && !dirty)) return;
  dirty = false;

  const dt = Math.min(clock.getDelta(), 0.05);
  elapsed += dt;
  flyInT = Math.min(1, flyInT + dt / 2.0);
  kickIntensity = Math.max(0, kickIntensity - dt * 2.2);

  // Update uniforms
  backdropMat.uniforms.uTime.value = elapsed;
  floorMat.uniforms.uTime.value = elapsed;
  floorMat.uniforms.uRipples.value = ripples.map(r => new THREE.Vector3(r.center.x, r.center.y, r.time));
  coreMat.uniforms.uTime.value = elapsed;
  coreMat.uniforms.uPower.value = state.failed ? 0.08 : (0.35 + state.power * 0.65);

  wireIco.rotation.y += dt * (0.4 + state.power * 0.7);
  wireIco.rotation.x += dt * 0.25;
  gyroRings.forEach((r, idx) => {
    r.rotation.x += dt * (0.5 + idx * 0.3) * (state.failed ? 0.15 : 1);
    r.rotation.y += dt * (0.4 - idx * 0.25) * (state.failed ? 0.15 : 1);
  });

  // Spiral glyphs inward
  const count = glyphAngles.length;
  for (let i = 0; i < count; i++) {
    const ix = i * 3;
    let x = glyphPositions[ix];
    let z = glyphPositions[ix + 2];
    let r = Math.hypot(x, z);
    const speed = glyphVelocities[i] * (0.5 + state.power);
    r -= dt * speed * 1.1;
    glyphAngles[i] += dt * (0.65 + (4.0 / Math.max(1.0, r)) * 0.45);
    if (r < 0.75) {
      r = 6.5 + Math.random() * 3.5;
      glyphPositions[ix + 1] = (Math.random() - 0.5) * 4.2;
    }
    glyphPositions[ix] = Math.cos(glyphAngles[i]) * r;
    glyphPositions[ix + 2] = Math.sin(glyphAngles[i]) * r;
  }
  glyphPoints.geometry.attributes.position.needsUpdate = true;

  // Data beams
  beamPool.forEach((b, idx) => {
    if (!state.failed && Math.random() < 0.03 * (0.3 + state.power)) {
      b.life = 1.0;
      b.mesh.visible = true;
      const dist = 3.6;
      b.mesh.position.set(Math.cos(b.angle) * dist, (idx % 3 - 1) * 0.7, Math.sin(b.angle) * dist);
      b.mesh.lookAt(0, 0, 0);
      b.mesh.rotateX(Math.PI / 2);
    }
    if (b.life > 0) {
      b.life -= dt * 2.2;
      b.mesh.material.opacity = Math.max(0, b.life * 0.65);
      b.mesh.position.multiplyScalar(0.95);
      if (b.life <= 0) b.mesh.visible = false;
    }
  });

  // Shockwaves
  shockwaves.forEach(sw => {
    if (sw.age < 1.8) {
      sw.age += dt * 1.6;
      const s = 1.5 + sw.age * 7.5;
      sw.sprite.scale.set(s, s, 1);
      sw.sprite.material.opacity = Math.max(0, (1 - sw.age / 1.8) * 0.65);
      if (sw.age >= 1.8) sw.sprite.visible = false;
    }
  });

  // Slabs
  const targetSlabs = Math.min(10, Math.max(state.sectionsCount, state.stageIndex + 1));
  slabs.forEach((s, i) => {
    if (i < targetSlabs && !s.active) {
      s.active = true;
      s.mesh.visible = true;
    }
    if (s.active) {
      s.mat.uniforms.uAge.value += dt;
      s.mat.uniforms.uStyled.value = state.stageIndex >= 2 ? 1.0 : 0.0;
      s.mat.uniforms.uShimmer.value = state.stageIndex >= 4 ? 1.0 : 0.0;
      if (state.failed) {
        s.mesh.position.lerp(s.basePos.clone().multiplyScalar(1.6), dt * 1.5);
      } else if (revealMode) {
        s.mesh.position.lerp(new THREE.Vector3(0, 0, 2.2), dt * 3.5);
        s.mesh.lookAt(camera.position);
      }
    }
  });

  // Stage nodes
  arcMat.uniforms.uProgress.value = state.progress;
  stageNodes.forEach((sn, idx) => {
    const lit = idx <= state.stageIndex;
    sn.node.material.opacity = lit ? 0.95 : 0.25;
    sn.label.material.opacity = lit ? 0.95 : 0.38;
  });

  // Bloom strength ~ 0.34 + power*0.14
  bloomPass.strength = 0.34 + state.power * 0.14 + kickIntensity * 0.2;

  // Camera orbit + fly-in + kick + reveal
  const easeFly = 1 - Math.pow(1 - flyInT, 3);
  const orbitA = elapsed * 0.16 + dragOffset.x;
  let camR = THREE.MathUtils.lerp(15.0, 8.2, easeFly) - kickIntensity * 0.8;
  let camY = THREE.MathUtils.lerp(5.2, 1.55, easeFly) + dragOffset.y + tiltOffset.y * 0.6;
  let fov = 56 + kickIntensity * 5;

  if (revealMode) {
    revealT += dt / 1.5;
    camR = THREE.MathUtils.lerp(8.2, 2.4, Math.min(1, revealT));
    fov = 56 + Math.sin(Math.min(1, revealT) * Math.PI) * 14;
    postPass.uniforms.uFlash.value = revealT < 0.25 ? (0.25 - revealT) * 2.4 : 0;
    if (revealT >= 1.0) {
      revealMode = false;
      window.ForgeBridge?.onRevealFinished?.();
    }
  } else {
    postPass.uniforms.uFlash.value = 0;
  }

  camera.fov = fov;
  camera.updateProjectionMatrix();
  camera.position.set(
    Math.sin(orbitA) * camR + tiltOffset.x * 0.6 + (Math.random() - 0.5) * kickIntensity * 0.15,
    camY,
    Math.cos(orbitA) * camR
  );
  camera.lookAt(0, 0, 0);

  composer.render();
}

window.Forge = {
  init(themeJson) {
    try {
      const parsed = typeof themeJson === 'string' ? JSON.parse(themeJson) : themeJson;
      theme = { ...theme, ...parsed };
      buildScene();
      initialized = true;
      dirty = true;
      window.addEventListener('pointerdown', (e) => { lastPointer = { x: e.clientX, y: e.clientY }; });
      window.addEventListener('pointermove', (e) => {
        if (!lastPointer) return;
        dragOffset.x += (e.clientX - lastPointer.x) * 0.004;
        dragOffset.y = THREE.MathUtils.clamp(dragOffset.y + (e.clientY - lastPointer.y) * 0.004, -1.5, 2.5);
        lastPointer = { x: e.clientX, y: e.clientY };
        dirty = true;
      });
      window.addEventListener('pointerup', () => { lastPointer = null; });
      window.addEventListener('deviceorientation', (e) => {
        if (theme.reducedMotion) return;
        tiltOffset.x = THREE.MathUtils.clamp((e.gamma || 0) / 45, -1, 1);
        tiltOffset.y = THREE.MathUtils.clamp((e.beta || 0) / 45, -1, 1);
      });
      document.addEventListener('visibilitychange', () => {
        isPaused = document.hidden;
        if (!isPaused && !theme.reducedMotion) {
          clock.getDelta();
          renderFrame();
        }
      });
      renderFrame();
      window.ForgeBridge?.onReady?.();
    } catch (err) {
      window.ForgeBridge?.onWebGLFailed?.(String(err));
    }
  },

  update(stateJson) {
    if (!initialized || disposed) return;
    const next = typeof stateJson === 'string' ? JSON.parse(stateJson) : stateJson;
    if (next.stageIndex !== undefined && next.stageIndex !== state.stageIndex) {
      kickIntensity = 1.0;
      triggerPulse(0, 0);
    }
    state = { ...state, ...next };
    const logs = state.log || [];
    logCards.forEach((card, idx) => {
      const text = logs[logs.length - 1 - idx] || '';
      if (text !== card.lastText) {
        card.lastText = text;
        if (text) {
          card.sprite.material.map?.dispose();
          card.sprite.material.map = createTextLabelTexture(text, 'rgba(23,20,58,0.82)', theme.textPrimary, theme.lagoon);
          card.sprite.material.opacity = 0.85;
        } else {
          card.sprite.material.opacity = 0;
        }
      }
    });
    dirty = true;
    if (theme.reducedMotion) renderFrame();
  },

  triggerReveal() {
    if (!initialized || disposed) return;
    revealMode = true;
    revealT = 0;
    triggerPulse(0, 0);
    dirty = true;
    if (theme.reducedMotion) {
      window.ForgeBridge?.onRevealFinished?.();
    }
  },

  triggerFail() {
    state.failed = true;
    document.body.classList.add('forge-failed');
    dirty = true;
    if (theme.reducedMotion) renderFrame();
  },

  resize(w, h) {
    if (!initialized || disposed) return;
    camera.aspect = w / Math.max(1, h);
    camera.updateProjectionMatrix();
    renderer.setSize(w, h, false);
    composer.setSize(w, h);
    bloomPass.resolution.set(Math.max(1, Math.floor(w / 2)), Math.max(1, Math.floor(h / 2)));
    dirty = true;
  },

  dispose() {
    disposed = true;
    cancelAnimationFrame(rafId);
    scene?.traverse((obj) => {
      obj.geometry?.dispose?.();
      if (Array.isArray(obj.material)) {
        obj.material.forEach(m => { m.map?.dispose?.(); m.dispose?.(); });
      } else if (obj.material) {
        obj.material.map?.dispose?.();
        obj.material.dispose?.();
      }
    });
    composer?.dispose?.();
    renderer?.dispose?.();
  }
};
