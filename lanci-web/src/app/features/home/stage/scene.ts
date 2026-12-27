import * as THREE from 'three';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { createCards } from './cards';
import { DESKTOP, MOBILE, Pose, poseAt } from './keyframes';
import { buildMark } from './mark-geometry';

export interface SceneOptions {
  /** The person asked their system for less motion: one still frame, no loop. */
  reducedMotion: boolean;
  /** A phone-sized screen: portrait framing, fewer cards, lower pixel density. */
  small: boolean;
}

export interface Scene3D {
  setProgress(p: number): void;
  setPointer(x: number, y: number): void;
  setVisible(visible: boolean): void;
  resize(width: number, height: number, small: boolean): void;
  stats(): { calls: number; triangles: number };
  dispose(): void;
}

const POSE_NAMES: (keyof Pose)[] = ['camZ', 'markX', 'markY', 'markRotY', 'markScale', 'ring', 'cards'];
const { damp } = THREE.MathUtils;

function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = reject;
    image.src = url;
  });
}

/** The whole 3D scene: the logo mark, a verification ring, and a fan of project cards. */
export async function createScene(canvas: HTMLCanvasElement, opts: SceneOptions): Promise<Scene3D> {
  let { small } = opts;
  const still = opts.reducedMotion;
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: 'high-performance' });
  renderer.setClearColor(0x000000, 0);
  renderer.toneMapping = THREE.NeutralToneMapping; // keeps the brand blue and purple true (AgX and ACES dull them)
  renderer.toneMappingExposure = 1;

  const scene = new THREE.Scene();
  const pmrem = new THREE.PMREMGenerator(renderer);
  const environment = pmrem.fromScene(new RoomEnvironment(), 0.04);
  scene.environment = environment.texture; // soft studio light and the reflections in the glossy mark
  scene.environmentIntensity = 0.55;
  const key = new THREE.DirectionalLight('#ffffff', 1.7);
  key.position.set(3, 4, 5);
  const rim = new THREE.DirectionalLight('#7b2ff7', 1.6);
  rim.position.set(-4, 1, -3);
  scene.add(key, rim);
  const camera = new THREE.PerspectiveCamera(32, 1, 0.1, 100);

  // the mark: the logo's own shapes, glossy, the small triangle floating in front of the "L"
  const rig = new THREE.Group();
  const material = new THREE.MeshPhysicalMaterial({
    vertexColors: true, metalness: 0, roughness: 0.38, clearcoat: 0.55, clearcoatRoughness: 0.22,
  });
  const [body, inner] = buildMark(await loadImage('logo-mark.png'));
  const innerMesh = new THREE.Mesh(inner, material);
  innerMesh.position.z = 0.28;
  rig.add(new THREE.Mesh(body, material), innerMesh);

  // the verification ring
  const ringMaterial = new THREE.MeshBasicMaterial({ color: '#22c7e0', transparent: true, opacity: 0 });
  const ring = new THREE.Mesh(new THREE.TorusGeometry(1.5, 0.02, 12, 160), ringMaterial);
  const ring2 = new THREE.Mesh(new THREE.TorusGeometry(1.8, 0.012, 12, 160), ringMaterial);
  ring2.rotation.x = Math.PI / 2.6;
  rig.add(ring, ring2);

  const cards = createCards(small ? 8 : 14, small);
  scene.add(rig, cards.mesh);

  let keys = small ? MOBILE : DESKTOP;
  let target = poseAt(keys, 0);
  const current: Pose = { ...target };
  const pointer = { x: 0, y: 0, sx: 0, sy: 0 };
  let last = 0;

  const draw = (time: number): void => {
    rig.position.set(current.markX, current.markY + (still ? 0 : Math.sin(time * 0.0011) * 0.06), 0);
    rig.rotation.set(pointer.sy * -0.18, current.markRotY + pointer.sx * 0.3, 0);
    rig.scale.setScalar(current.markScale);
    ringMaterial.opacity = current.ring * 0.7;
    ring.visible = ring2.visible = current.ring > 0.01;
    ring.rotation.z = time * 0.0002;
    cards.place(current.cards, current.markY * 0.4, time);
    camera.position.set(pointer.sx * 0.3, pointer.sy * 0.2, current.camZ);
    camera.lookAt(0, 0, 0);
    renderer.render(scene, camera);
  };

  const tick = (time: number): void => {
    const dt = Math.min((time - last) / 1000, 0.1);
    last = time;
    for (const name of POSE_NAMES) current[name] = damp(current[name], target[name], 4.5, dt);
    pointer.sx = damp(pointer.sx, pointer.x, 4, dt);
    pointer.sy = damp(pointer.sy, pointer.y, 4, dt);
    draw(time);
  };

  return {
    setProgress(p) {
      target = poseAt(keys, still ? 0 : p);
      if (still) Object.assign(current, target);
    },
    setPointer(x, y) {
      [pointer.x, pointer.y] = still ? [0, 0] : [x, y];
    },
    setVisible(visible) {
      if (still) {
        if (visible) draw(0); // one still frame is enough
        return;
      }
      last = performance.now();
      renderer.setAnimationLoop(visible ? tick : null);
    },
    resize(width, height, isSmall) {
      small = isSmall;
      keys = small ? MOBILE : DESKTOP;
      target = poseAt(keys, 0);
      renderer.setPixelRatio(Math.min(window.devicePixelRatio, small ? 1.5 : 2)); // sharp, not slow
      renderer.setSize(width, height, false);
      camera.aspect = width / Math.max(1, height);
      camera.fov = small ? 38 : 32;
      camera.updateProjectionMatrix();
      if (still) {
        Object.assign(current, target);
        draw(0);
      }
    },
    stats: () => ({ calls: renderer.info.render.calls, triangles: renderer.info.render.triangles }),
    dispose() {
      renderer.setAnimationLoop(null);
      body.dispose();
      inner.dispose();
      ring.geometry.dispose();
      ring2.geometry.dispose();
      [material, ringMaterial].forEach((m) => m.dispose());
      cards.dispose();
      environment.dispose();
      pmrem.dispose();
      renderer.dispose();
      renderer.forceContextLoss();
    },
  };
}
