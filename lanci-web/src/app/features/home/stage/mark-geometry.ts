import * as THREE from 'three';
import { mergeVertices } from 'three/addons/utils/BufferGeometryUtils.js';
import { DX, DY, Point, simplify, soften, trace } from './outline';

/**
 * Turns the real LANCI logo (public/logo-mark.png) into 3D: find each shape in the picture, trace its outline,
 * simplify it, extrude it with a rounded edge, and paint every point with the logo's own gradient. So the 3D mark
 * is the brand's mark, not a lookalike, and it changes if the logo file changes.
 */
interface Picture {
  w: number;
  h: number;
  rgba: Uint8ClampedArray;
}

function readPicture(image: HTMLImageElement): Picture {
  const canvas = document.createElement('canvas');
  canvas.width = image.naturalWidth;
  canvas.height = image.naturalHeight;
  const ctx = canvas.getContext('2d', { willReadFrequently: true })!;
  ctx.drawImage(image, 0, 0);
  return { w: canvas.width, h: canvas.height, rgba: ctx.getImageData(0, 0, canvas.width, canvas.height).data };
}

/** The separate shapes of the picture (8-connected), each with its first pixel in reading order. */
function shapes(w: number, h: number, solid: (x: number, y: number) => boolean): { start: Point; area: number }[] {
  const seen = new Uint8Array(w * h);
  const found: { start: Point; area: number }[] = [];
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      if (!solid(x, y) || seen[y * w + x]) continue;
      let area = 0;
      const stack: Point[] = [[x, y]];
      seen[y * w + x] = 1;
      while (stack.length) {
        const [cx, cy] = stack.pop()!;
        area++;
        for (let d = 0; d < 8; d++) {
          const nx = cx + DX[d];
          const ny = cy + DY[d];
          if (solid(nx, ny) && !seen[ny * w + nx]) {
            seen[ny * w + nx] = 1;
            stack.push([nx, ny]);
          }
        }
      }
      if (area > 40 * SMOOTH * SMOOTH) found.push({ start: [x, y], area });
    }
  }
  return found;
}

const SMOOTH = 3; // outlines are traced on a copy of the picture enlarged this many times

/** Is the picture solid here? The enlarged copy blends neighbouring pixels, so curves come out round, not stepped. */
function solidAt(pic: Picture, x: number, y: number): boolean {
  const fx = x / SMOOTH - 0.5;
  const fy = y / SMOOTH - 0.5;
  const x0 = Math.floor(fx);
  const y0 = Math.floor(fy);
  const alpha = (px: number, py: number) =>
    px < 0 || py < 0 || px >= pic.w || py >= pic.h ? 0 : pic.rgba[(py * pic.w + px) * 4 + 3];
  const tx = fx - x0;
  const ty = fy - y0;
  const top = alpha(x0, y0) * (1 - tx) + alpha(x0 + 1, y0) * tx;
  const bottom = alpha(x0, y0 + 1) * (1 - tx) + alpha(x0 + 1, y0 + 1) * tx;
  return top * (1 - ty) + bottom * ty > 128;
}

/** The 3D mark: one geometry per shape in the logo (the big "L" and the small triangle), 2 units tall. */
export function buildMark(image: HTMLImageElement, depth = 0.4): THREE.BufferGeometry[] {
  const pic = readPicture(image);
  const big = { w: pic.w * SMOOTH, h: pic.h * SMOOTH };
  const solid = (x: number, y: number) => x >= 0 && y >= 0 && x < big.w && y < big.h && solidAt(pic, x, y);
  const unit = 2 / big.h;
  const toWorld = (p: Point): [number, number] => [(p[0] - big.w / 2) * unit, -(p[1] - big.h / 2) * unit];
  const colorAt = (x: number, y: number, c: THREE.Color): void => {
    let px = Math.round((x / unit + big.w / 2) / SMOOTH);
    let py = Math.round((-y / unit + big.h / 2) / SMOOTH);
    const opaque = (qx: number, qy: number) => qx >= 0 && qy >= 0 && qx < pic.w && qy < pic.h && pic.rgba[(qy * pic.w + qx) * 4 + 3] > 128;
    for (let i = 0; i < 8 && !opaque(px, py); i++) { // a bevelled edge lands just outside the shape: step inward
      px += Math.sign(pic.w / 2 - px);
      py += Math.sign(pic.h / 2 - py);
    }
    const o = (Math.min(pic.h - 1, Math.max(0, py)) * pic.w + Math.min(pic.w - 1, Math.max(0, px))) * 4;
    c.setRGB(pic.rgba[o] / 255, pic.rgba[o + 1] / 255, pic.rgba[o + 2] / 255, THREE.SRGBColorSpace);
  };

  const parts = shapes(big.w, big.h, solid).map(({ start }) => {
    const outline = soften(simplify(trace(solid, start[0], start[1]), 1.1)).map(toWorld);
    const shape = new THREE.Shape(outline.map(([x, y]) => new THREE.Vector2(x, y)));
    const raw = new THREE.ExtrudeGeometry(shape, {
      depth, bevelEnabled: true, bevelThickness: 0.07, bevelSize: 0.05, bevelOffset: -0.05, bevelSegments: 5,
    });
    raw.deleteAttribute('normal');
    raw.deleteAttribute('uv');
    const geometry = mergeVertices(raw, 1e-4); // shared points, so the surface shades smoothly
    geometry.computeVertexNormals();
    const pos = geometry.getAttribute('position');
    const colors = new Float32Array(pos.count * 3);
    const c = new THREE.Color();
    for (let i = 0; i < pos.count; i++) {
      colorAt(pos.getX(i), pos.getY(i), c);
      c.toArray(colors, i * 3);
    }
    geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3));
    geometry.translate(0, 0, -depth / 2);
    raw.dispose();
    return geometry;
  });

  // the logo is not centred in its picture: put the middle of the whole mark at the origin
  const box = new THREE.Box3();
  parts.forEach((part) => box.union(part.boundingBox ?? (part.computeBoundingBox(), part.boundingBox!)));
  const middle = box.getCenter(new THREE.Vector3());
  parts.forEach((part) => part.translate(-middle.x, -middle.y, 0));
  return parts;
}
