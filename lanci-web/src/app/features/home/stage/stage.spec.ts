import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18n } from '../../../core/i18n/i18n';
import { DESKTOP, MOBILE, panelAt, poseAt } from './keyframes';
import { HeroStage, SCENE_LOADER, hasWebGL } from './hero-stage';
import { simplify, soften, trace } from './outline';
import { buildMark } from './mark-geometry';
import type { Scene3D, SceneOptions } from './scene';

describe('3D stage: story, outline, geometry', () => {
  it('the scroll story starts at the first pose, ends at the last, and eases in between', () => {
    expect(poseAt(DESKTOP, 0)).toEqual(DESKTOP[0].pose);
    expect(poseAt(DESKTOP, 1)).toEqual(DESKTOP[2].pose);
    expect(poseAt(DESKTOP, 0.5)).toEqual(DESKTOP[1].pose);
    const quarter = poseAt(DESKTOP, 0.25);
    expect(quarter.markX).toBeLessThan(DESKTOP[0].pose.markX);
    expect(quarter.markX).toBeGreaterThan(DESKTOP[1].pose.markX);
    expect(poseAt(DESKTOP, -3)).toEqual(DESKTOP[0].pose); // never beyond either end
    expect(poseAt(DESKTOP, 9)).toEqual(DESKTOP[2].pose);
  });

  it('on a phone the mark stays above the text in every pose', () => {
    expect(MOBILE.every((k) => k.pose.markX === 0 && k.pose.markY > 1.5)).toBeTrue();
    expect(DESKTOP[0].pose.markX).toBeGreaterThan(0); // text left, mark right...
    expect(DESKTOP[1].pose.markX).toBeLessThan(0); // ...then they swap
  });

  it('each third of the scroll belongs to one text panel', () => {
    expect([0, 0.2, 0.3, 0.5, 0.7, 0.8, 1].map(panelAt)).toEqual([0, 0, 1, 1, 1, 2, 2]);
  });

  it('traces the edge of a shape and simplifies it to its corners', () => {
    const inside = (x: number, y: number) => x >= 2 && x <= 9 && y >= 3 && y <= 8; // a solid rectangle
    const edge = trace(inside, 2, 3);
    expect(edge.length).toBe(2 * (8 - 1) + 2 * (6 - 1)); // every pixel on its border, once
    expect(edge.every(([x, y]) => x === 2 || x === 9 || y === 3 || y === 8)).toBeTrue();
    const corners = simplify(edge, 0.5);
    expect(corners.length).toBe(4);
    expect(soften(corners).length).toBe(8); // one corner-cutting pass doubles the points
    expect(trace(() => false, 0, 0).length).toBe(1); // a lone pixel is just itself
    expect(simplify([[0, 0], [1, 1], [2, 0]], 1).length).toBe(3); // too short to simplify
  });

  it('builds the mark from a picture: one solid per shape, smooth, painted from the picture, centred, light', async () => {
    const canvas = document.createElement('canvas');
    canvas.width = 120;
    canvas.height = 90;
    const g = canvas.getContext('2d')!;
    g.fillStyle = '#7b2ff7';
    g.beginPath(); g.moveTo(30, 80); g.lineTo(60, 10); g.lineTo(90, 80); g.closePath(); g.fill(); // a big triangle
    g.fillStyle = '#22c7e0';
    g.fillRect(96, 12, 16, 16); // a small separate square
    const image = new Image();
    image.src = canvas.toDataURL();
    await image.decode();

    const parts = buildMark(image);
    expect(parts.length).toBe(2);
    parts.forEach((part) => {
      expect(part.getAttribute('color').count).toBe(part.getAttribute('position').count);
      expect(part.getAttribute('normal')).toBeDefined();
      expect(part.getAttribute('position').count).toBeLessThan(20000); // light enough for a phone
    });
    // the colours come from the picture: the first shape is violet, the second is cyan
    const rgb = (i: number) => parts[i].getAttribute('color').array.slice(0, 3);
    expect(rgb(0)[2]).toBeGreaterThan(rgb(0)[1]); // violet: more blue than green
    expect(rgb(1)[1]).toBeGreaterThan(rgb(1)[0]); // cyan: more green than red
    // the middle of the whole mark is the origin
    let minX = Infinity, maxX = -Infinity;
    parts.forEach((p) => { p.computeBoundingBox(); minX = Math.min(minX, p.boundingBox!.min.x); maxX = Math.max(maxX, p.boundingBox!.max.x); });
    expect(Math.abs(minX + maxX)).toBeLessThan(0.01);
    parts.forEach((p) => p.dispose());
  });
});

describe('the real 3D scene', () => {
  it('draws the LANCI mark and the cards within a phone-friendly budget, and cleans up', async function () {
    if (!hasWebGL()) return pending('this browser has no WebGL');
    const { createScene } = await import('./scene');
    const canvas = document.createElement('canvas');
    document.body.appendChild(canvas);
    const scene = await createScene(canvas, { reducedMotion: false, small: false });
    scene.resize(640, 480, false);
    scene.setProgress(1); // the last pose shows everything: mark, ring, cards
    scene.setVisible(true);
    await new Promise((resolve) => setTimeout(resolve, 600));
    const { calls, triangles } = scene.stats();
    expect(calls).toBeGreaterThan(0);
    expect(calls).toBeLessThan(30); // draw calls
    expect(triangles).toBeLessThan(100_000);
    scene.setPointer(0.5, -0.5);
    scene.resize(390, 844, true); // a phone
    scene.setVisible(false);
    scene.dispose();
    canvas.remove();
  });

  it('with reduced motion it draws one still frame and no loop', async function () {
    if (!hasWebGL()) return pending('this browser has no WebGL');
    const { createScene } = await import('./scene');
    const canvas = document.createElement('canvas');
    document.body.appendChild(canvas);
    const scene = await createScene(canvas, { reducedMotion: true, small: true });
    scene.resize(390, 600, true);
    scene.setProgress(0.7); // ignored: nothing moves
    scene.setPointer(1, 1);
    scene.setVisible(true);
    expect(scene.stats().calls).toBeGreaterThan(0);
    scene.dispose();
    canvas.remove();
  });
});

describe('HeroStage', () => {
  class FakeScene implements Scene3D {
    calls: string[] = [];
    progress: number[] = [];
    setProgress(p: number) { this.progress.push(p); }
    setPointer(x: number, y: number) { this.calls.push(`pointer ${x.toFixed(1)},${y.toFixed(1)}`); }
    setVisible(v: boolean) { this.calls.push(`visible ${v}`); }
    resize(_w: number, _h: number, small: boolean) { this.calls.push(`resize ${small}`); }
    stats() { return { calls: 1, triangles: 1 }; }
    dispose() { this.calls.push('dispose'); }
  }

  let fake: FakeScene;
  let options: SceneOptions | undefined;
  let failing = false;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;

  async function open(): Promise<ComponentFixture<HeroStage>> {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(), provideRouter([]),
        { provide: SCENE_LOADER, useValue: async () => ({ createScene: async (_c: HTMLCanvasElement, o: SceneOptions) => {
          if (failing) throw new Error('no scene');
          options = o;
          return fake;
        } }) },
      ],
    });
    TestBed.inject(I18n).set('en');
    const f = TestBed.createComponent(HeroStage);
    f.detectChanges();
    await new Promise((resolve) => setTimeout(resolve, 200));
    f.detectChanges();
    return f;
  }

  beforeEach(() => { fake = new FakeScene(); options = undefined; failing = false; });

  it('puts real text over the scene, the first screen active and the others out of reach of keyboard and screen reader focus', async () => {
    const f = await open();
    expect(root(f).querySelector('h1')?.textContent).toContain('Real projects for Tunisian students');
    expect(root(f).querySelector('canvas')?.getAttribute('role')).toBe('img');
    expect(root(f).querySelector('canvas')?.getAttribute('aria-label')).toContain('3D');
    const inert = [...root(f).querySelectorAll('.panel')].map((p) => p.hasAttribute('inert'));
    expect(inert).toEqual([false, true, true]);
    expect(root(f).querySelector('.stage')?.classList.contains('flat')).toBeFalse();
    f.destroy();
  });

  it('starts the scene, draws when visible, follows the scroll, and cleans up on leaving', async () => {
    if (!hasWebGL()) return pending('this browser has no WebGL');
    const f = await open();
    expect(options).toEqual({ reducedMotion: matchMedia('(prefers-reduced-motion: reduce)').matches, small: matchMedia('(max-width: 800px)').matches });
    expect(fake.calls).toContain('visible true');
    expect(root(f).querySelector('.stage')?.classList.contains('ready')).toBeTrue();
    dispatchEvent(new Event('scroll'));
    await new Promise((resolve) => setTimeout(resolve, 60));
    expect(fake.progress.length).toBeGreaterThan(0);
    dispatchEvent(new PointerEvent('pointermove', { clientX: innerWidth, clientY: 0, pointerType: 'mouse' }));
    dispatchEvent(new PointerEvent('pointermove', { clientX: 0, clientY: 0, pointerType: 'touch' })); // touch has no hover
    expect(fake.calls.filter((c) => c.startsWith('pointer'))).toEqual(['pointer 1.0,1.0']);
    f.destroy();
    expect(fake.calls).toContain('dispose');
  });

  it('shows the flat page, with the picture, when the scene cannot start', async () => {
    failing = true;
    const f = await open();
    expect(root(f).querySelector('.stage')?.classList.contains('flat')).toBeTrue();
    expect(root(f).querySelector('.poster')).not.toBeNull();
    expect(fake.calls).not.toContain('visible true');
    f.destroy();
  });

  it('does not even load the 3D code when WebGL is missing', async () => {
    const original = HTMLCanvasElement.prototype.getContext;
    spyOn(HTMLCanvasElement.prototype, 'getContext').and.callFake(function (this: HTMLCanvasElement, type: string, ...rest: unknown[]) {
      return /webgl/.test(type) ? null : (original as (...a: unknown[]) => unknown).call(this, type, ...rest);
    } as never);
    expect(hasWebGL()).toBeFalse();
    const f = await open();
    expect(root(f).querySelector('.stage')?.classList.contains('flat')).toBeTrue();
    expect(options).toBeUndefined(); // the loader was never asked
    f.destroy();
  });
});
