import { Directive, ElementRef, OnDestroy, afterNextRender, inject, input, numberAttribute } from '@angular/core';

const waiting = new WeakMap<Element, () => void>();
let shared: IntersectionObserver | undefined;
let heard = false; // did the browser ever tell us anything? (a hidden tab never does)

function observer(): IntersectionObserver {
  shared ??= new IntersectionObserver((entries) => {
    heard = true;
    for (const entry of entries) {
      if (!entry.isIntersecting) continue;
      waiting.get(entry.target)?.();
      waiting.delete(entry.target);
      shared?.unobserve(entry.target);
    }
  }, { rootMargin: '0px 0px -8% 0px', threshold: 0.1 });
  return shared;
}

/**
 * Fades and lifts an element in when it scrolls into view. `[appReveal]="120"` waits 120 ms first, so a row of
 * items arrives one after another. With "reduce motion" on, or in a browser without IntersectionObserver, the
 * element is simply there. A hidden tab never reports visibility, so after 1.5 s everything is shown anyway:
 * content must never stay invisible.
 */
@Directive({ selector: '[appReveal]', host: { class: 'reveal' } })
export class Reveal implements OnDestroy {
  readonly delay = input(0, { alias: 'appReveal', transform: numberAttribute });

  private readonly el = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
  private timer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    afterNextRender(() => {
      const show = () => this.el.classList.add('in');
      if (matchMedia('(prefers-reduced-motion: reduce)').matches || typeof IntersectionObserver === 'undefined') {
        show();
        return;
      }
      this.el.style.setProperty('--d', `${this.delay()}ms`);
      waiting.set(this.el, show);
      observer().observe(this.el);
      this.timer = setTimeout(() => !heard && show(), 1500);
    });
  }

  ngOnDestroy(): void {
    clearTimeout(this.timer);
    waiting.delete(this.el);
    shared?.unobserve(this.el);
  }
}

/** For tests only: forget the shared observer, so each test can bring its own. */
export function resetRevealForTests(): void {
  shared = undefined;
  heard = false;
}
