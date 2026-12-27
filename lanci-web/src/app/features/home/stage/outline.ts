/**
 * Finding the outline of a shape in a picture: walk around its edge (Moore-neighbour tracing), drop the points
 * that lie on straight stretches (Douglas-Peucker) and cut the corners once so curves come out round.
 */
export type Point = [number, number];

export const DX = [-1, -1, 0, 1, 1, 1, 0, -1]; // clockwise from west
export const DY = [0, -1, -1, -1, 0, 1, 1, 1];

const dirOf = (dx: number, dy: number): number => DX.findIndex((v, i) => v === dx && DY[i] === dy);

/** Moore-neighbour tracing: walks around the edge of the shape whose first pixel (reading order) is (sx, sy). */
export function trace(inside: (x: number, y: number) => boolean, sx: number, sy: number): Point[] {
  const out: Point[] = [];
  let x = sx;
  let y = sy;
  let back = 0; // the start pixel has nothing to its west
  for (let guard = 0; guard < 200000; guard++) {
    out.push([x, y]);
    let moved = false;
    for (let k = 1; k <= 8 && !moved; k++) {
      const d = (back + k) % 8;
      if (inside(x + DX[d], y + DY[d])) {
        const prev = (back + k - 1) % 8;
        const nx = x + DX[d];
        const ny = y + DY[d];
        back = dirOf(x + DX[prev] - nx, y + DY[prev] - ny);
        x = nx;
        y = ny;
        moved = true;
      }
    }
    if (!moved || (x === sx && y === sy)) break;
  }
  return out;
}

function distanceToLine(p: Point, a: Point, b: Point): number {
  const [dx, dy] = [b[0] - a[0], b[1] - a[1]];
  const len = Math.hypot(dx, dy) || 1;
  return Math.abs(dx * (a[1] - p[1]) - dy * (a[0] - p[0])) / len;
}

function douglasPeucker(pts: Point[], eps: number): Point[] {
  if (pts.length < 3) return pts;
  let index = 0;
  let worst = 0;
  for (let i = 1; i < pts.length - 1; i++) {
    const d = distanceToLine(pts[i], pts[0], pts[pts.length - 1]);
    if (d > worst) [index, worst] = [i, d];
  }
  if (worst <= eps) return [pts[0], pts[pts.length - 1]];
  return [...douglasPeucker(pts.slice(0, index + 1), eps).slice(0, -1), ...douglasPeucker(pts.slice(index), eps)];
}

/** Fewer points for a closed outline: split it at the farthest point and simplify both halves. */
export function simplify(ring: Point[], eps: number): Point[] {
  if (ring.length < 4) return ring;
  let far = 0;
  let best = -1;
  ring.forEach((p, i) => {
    const d = Math.hypot(p[0] - ring[0][0], p[1] - ring[0][1]);
    if (d > best) [far, best] = [i, d];
  });
  const a = douglasPeucker(ring.slice(0, far + 1), eps);
  const b = douglasPeucker([...ring.slice(far), ring[0]], eps);
  return [...a.slice(0, -1), ...b.slice(0, -1)];
}

/** One corner-cutting pass: sharp pixel corners become the soft corners of the original logo. */
export function soften(ring: Point[]): Point[] {
  return ring.flatMap((p, i) => {
    const q = ring[(i + 1) % ring.length];
    return [[0.75 * p[0] + 0.25 * q[0], 0.75 * p[1] + 0.25 * q[1]] as Point, [0.25 * p[0] + 0.75 * q[0], 0.25 * p[1] + 0.75 * q[1]] as Point];
  });
}
