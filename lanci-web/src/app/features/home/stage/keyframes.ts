/**
 * The story told while scrolling, as numbers. Scroll progress (0 at the top of the stage, 1 at its end) picks a
 * "pose": where the camera is, where the logo mark stands and how it is turned, and how visible the verification
 * ring and the project cards are. The scene eases toward the pose, so motion settles instead of snapping.
 */
export interface Pose {
  camZ: number;
  markX: number;
  markY: number;
  markRotY: number;
  markScale: number;
  ring: number;
  cards: number;
}

export interface Key {
  p: number;
  pose: Pose;
}

/** Wide screens: the text takes one side, the mark the other, and they swap. */
export const DESKTOP: Key[] = [
  { p: 0, pose: { camZ: 7.6, markX: 1.75, markY: 0, markRotY: -0.5, markScale: 1, ring: 0, cards: 0 } },
  { p: 0.5, pose: { camZ: 6.6, markX: -1.85, markY: 0.05, markRotY: 0.5, markScale: 0.9, ring: 1, cards: 0 } },
  { p: 1, pose: { camZ: 10.5, markX: 0, markY: 1.15, markRotY: 0, markScale: 0.62, ring: 0.3, cards: 1 } },
];

/** Portrait phones: the mark sits above the text, which is always at the bottom. */
export const MOBILE: Key[] = [
  { p: 0, pose: { camZ: 10, markX: 0, markY: 2.3, markRotY: -0.4, markScale: 0.85, ring: 0, cards: 0 } },
  { p: 0.5, pose: { camZ: 10, markX: 0, markY: 2.3, markRotY: 0.5, markScale: 0.85, ring: 1, cards: 0 } },
  { p: 1, pose: { camZ: 13, markX: 0, markY: 2.2, markRotY: 0, markScale: 0.6, ring: 0.3, cards: 1 } },
];

const smooth = (t: number): number => t * t * (3 - 2 * t);

/** Eases between the two keys around `p`; outside the range it holds the first or last pose. */
export function poseAt(keys: Key[], p: number): Pose {
  const x = Math.min(1, Math.max(0, p));
  const next = keys.findIndex((k) => k.p >= x);
  if (next <= 0) {
    return { ...keys[Math.max(0, next)].pose };
  }
  const a = keys[next - 1];
  const b = keys[next];
  if (x >= b.p) return { ...b.pose }; // exactly on a key: exactly that pose
  const t = smooth((x - a.p) / (b.p - a.p));
  const out = { ...a.pose };
  for (const name of Object.keys(out) as (keyof Pose)[]) {
    out[name] = a.pose[name] + (b.pose[name] - a.pose[name]) * t;
  }
  return out;
}

/** Which of the three text panels the progress belongs to (0, 1 or 2). */
export function panelAt(p: number): number {
  return p < 0.25 ? 0 : p < 0.75 ? 1 : 2;
}
