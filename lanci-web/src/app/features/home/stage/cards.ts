import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';

const TINTS = ['#ffffff', '#e6eeff', '#f0e8ff', '#e3fafd'];

/** A small "opportunity" drawn once and shared by every card: an avatar, a title and a few lines of text. */
function texture(): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = 320;
  canvas.height = 200;
  const g = canvas.getContext('2d')!;
  g.fillStyle = '#f7f9ff';
  g.fillRect(0, 0, 320, 200);
  g.fillStyle = '#2f6bff';
  g.beginPath();
  g.arc(46, 50, 20, 0, Math.PI * 2);
  g.fill();
  g.fillStyle = '#0b1030';
  g.fillRect(82, 38, 150, 13);
  g.fillStyle = '#b9c2dd';
  g.fillRect(82, 60, 108, 9);
  g.fillStyle = '#dfe3ef';
  [104, 124, 144].forEach((y, i) => g.fillRect(28, y, 264 - i * 40, 9));
  g.fillStyle = '#7b2ff7';
  g.fillRect(28, 166, 92, 22);
  const map = new THREE.CanvasTexture(canvas);
  map.colorSpace = THREE.SRGBColorSpace;
  map.anisotropy = 4;
  return map;
}

/** The project cards: one instanced mesh (one draw call). `spread` 0 gathers them at the centre, 1 fans them out. */
export function createCards(count: number, small: boolean) {
  const material = new THREE.MeshStandardMaterial({ map: texture(), roughness: 0.45, metalness: 0 });
  const mesh = new THREE.InstancedMesh(new RoundedBoxGeometry(1.5, 0.94, 0.05, 3, 0.06), material, count);
  const tint = new THREE.Color();
  for (let i = 0; i < count; i++) mesh.setColorAt(i, tint.set(TINTS[i % TINTS.length]));
  const dummy = new THREE.Object3D();

  return {
    mesh,
    place(spread: number, lift: number, time: number): void {
      mesh.visible = spread > 0.01;
      for (let i = 0; i < count; i++) {
        const own = THREE.MathUtils.clamp(spread * 1.5 - (i / count) * 0.5, 0, 1); // they arrive one after another
        const angle = (i / count) * Math.PI * 2 + time * 0.00008;
        const radius = 0.4 + own * (small ? 3.2 : 4.6);
        // they fan out across the upper part of the screen and mostly behind the mark, never over the text below
        dummy.position.set(Math.cos(angle) * radius, (small ? 0.9 : 1.3) + Math.sin(i * 2.1) * (small ? 1.1 : 1.5) + lift,
          Math.sin(angle) * radius * 0.35 - 1.6);
        dummy.rotation.set(0, -angle * 0.35, Math.sin(i * 1.3) * 0.12);
        dummy.scale.setScalar(own * (small ? 0.7 : 1));
        dummy.updateMatrix();
        mesh.setMatrixAt(i, dummy.matrix);
      }
      mesh.instanceMatrix.needsUpdate = true;
    },
    dispose(): void {
      mesh.geometry.dispose();
      material.map?.dispose();
      material.dispose();
    },
  };
}
