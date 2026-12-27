import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, InjectionToken, afterNextRender, inject, signal, viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthStore } from '../../../core/auth/auth-store';
import { I18n } from '../../../core/i18n/i18n';
import { panelAt } from './keyframes';
import type { Scene3D } from './scene';

/** Loads the 3D code only when the page needs it, so the first paint never waits for it. Tests replace this. */
export const SCENE_LOADER = new InjectionToken<() => Promise<typeof import('./scene')>>('SCENE_LOADER', {
  providedIn: 'root',
  factory: () => () => import('./scene'),
});

export function hasWebGL(): boolean {
  try {
    return !!document.createElement('canvas').getContext('webgl2');
  } catch {
    return false;
  }
}

/**
 * The top of the home page: a 3D LANCI mark on a fixed canvas, three screens of real text laid over it, and the
 * scroll moving the camera. The text is plain HTML (readable, translatable, indexable); the canvas never takes the
 * scroll or the clicks. Without WebGL, or with "reduce motion" set, the page is flat: a still image or frame.
 */
@Component({
  selector: 'app-hero-stage',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section #stage class="stage" [class.flat]="flat()" [class.ready]="ready()">
      <div class="sticky">
        <div class="visual">
          <img class="poster" src="logo-mark.png" alt="" aria-hidden="true" width="440" height="330" />
          <canvas #canvas role="img" [attr.aria-label]="t('stage_alt')"></canvas>
          <div class="fade" aria-hidden="true"></div>
        </div>

        <div class="panel p0" [attr.inert]="active() === 0 || flat() ? null : ''">
          <div class="copy">
            <h1>{{ t('home_title') }}</h1>
            <p class="lead">{{ t('home_lead') }}</p>
            <div class="row">
              @if (!store.signedIn()) {
                <a class="btn btn-primary" routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ t('signup_as_student') }}</a>
                <a class="btn" routerLink="/sign-up" [queryParams]="{ role: 'BUSINESS' }">{{ t('signup_as_business') }}</a>
              } @else {
                <a class="btn btn-primary" routerLink="/opportunities">{{ t('stage3_cta') }}</a>
              }
            </div>
            <span class="hint" aria-hidden="true">{{ t('stage_scroll') }} ↓</span>
          </div>
        </div>

        <div class="panel p1" [attr.inert]="active() === 1 || flat() ? null : ''">
          <div class="copy">
            <h2>{{ t('stage2_title') }}</h2>
            <p class="lead">{{ t('stage2_body') }}</p>
          </div>
        </div>

        <div class="panel p2" [attr.inert]="active() === 2 || flat() ? null : ''">
          <div class="copy">
            <h2>{{ t('stage3_title') }}</h2>
            <p class="lead">{{ t('stage3_body') }}</p>
            <div class="row"><a class="btn btn-primary" routerLink="/opportunities">{{ t('stage3_cta') }}</a></div>
          </div>
        </div>
      </div>
    </section>
  `,
  styleUrl: './hero-stage.css',
})
export class HeroStage {
  protected readonly t = inject(I18n).t;
  protected readonly store = inject(AuthStore);
  protected readonly flat = signal(false);
  protected readonly ready = signal(false);
  protected readonly active = signal(0);

  private readonly loader = inject(SCENE_LOADER);
  private readonly destroyRef = inject(DestroyRef);
  private readonly stage = viewChild.required<ElementRef<HTMLElement>>('stage');
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');

  constructor() {
    afterNextRender(() => void this.start());
  }

  private async start(): Promise<void> {
    const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
    const isSmall = () => matchMedia('(max-width: 800px)').matches;
    if (!hasWebGL()) {
      this.flat.set(true);
      return;
    }
    this.flat.set(reduced);
    const canvas = this.canvas().nativeElement;
    const stage = this.stage().nativeElement;
    let scene: Scene3D;
    try {
      scene = await (await this.loader()).createScene(canvas, { reducedMotion: reduced, small: isSmall() });
    } catch {
      this.flat.set(true); // the picture stays; nothing is broken
      return;
    }
    const fit = () => scene.resize(canvas.clientWidth, canvas.clientHeight, isSmall());
    const update = () => {
      const rect = stage.getBoundingClientRect();
      const p = reduced ? 0 : Math.min(1, Math.max(0, -rect.top / Math.max(1, rect.height - innerHeight)));
      stage.style.setProperty('--p', p.toFixed(4));
      scene.setProgress(p);
      this.active.set(panelAt(p));
    };
    let frame = 0;
    const onScroll = () => (frame ||= requestAnimationFrame(() => ((frame = 0), update())));
    const onPointer = (e: PointerEvent) => {
      if (e.pointerType !== 'touch') scene.setPointer((e.clientX / innerWidth) * 2 - 1, -(e.clientY / innerHeight) * 2 + 1);
    };
    const onResize = () => (fit(), update());
    const watcher = new IntersectionObserver(([entry]) => { // nobody sees it: stop drawing (battery)
      scene.setVisible(entry.isIntersecting);
      if (entry.isIntersecting) this.ready.set(true);
    });

    fit();
    update();
    watcher.observe(stage);
    addEventListener('scroll', onScroll, { passive: true });
    addEventListener('resize', onResize);
    addEventListener('pointermove', onPointer, { passive: true });
    this.destroyRef.onDestroy(() => {
      watcher.disconnect();
      removeEventListener('scroll', onScroll);
      removeEventListener('resize', onResize);
      removeEventListener('pointermove', onPointer);
      cancelAnimationFrame(frame);
      scene.dispose();
    });
  }
}
