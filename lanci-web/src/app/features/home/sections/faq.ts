import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { I18n } from '../../../core/i18n/i18n';
import { Reveal } from './reveal';

/** Six answers as a ruled list. Each is a native <details>, so it works with the keyboard and screen readers as it is. */
@Component({
  selector: 'app-faq',
  imports: [Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sec">
      <div class="page cols">
        <h2 appReveal>{{ t('faq_title') }}</h2>
        <div class="list" appReveal>
          @for (n of items; track n) {
            <details>
              <summary>{{ t(question(n)) }}</summary>
              <p>{{ t(answer(n)) }}</p>
            </details>
          }
        </div>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; background: #fff; }
    .cols { display: grid; grid-template-columns: 1fr 2fr; gap: clamp(28px, 6vw, 96px); align-items: start; }
    h2 { margin: 0; max-width: 8em; }
    .list { border-top: 1px solid var(--ink); }
    details { border-bottom: 1px solid var(--rule); }
    summary { cursor: pointer; list-style: none; display: flex; justify-content: space-between; align-items: baseline; gap: 20px; padding: 20px 0; font-size: 18px; font-weight: 500; }
    summary::-webkit-details-marker { display: none; }
    summary::after { content: '+'; flex: none; font-size: 24px; font-weight: 300; line-height: 1; color: var(--blue); transition: transform 0.25s ease; }
    details[open] summary::after { transform: rotate(45deg); }
    summary:hover { color: var(--blue); }
    summary:focus-visible { outline: 3px solid #b9ceff; outline-offset: 2px; }
    p { margin: 0 0 22px; max-width: 56ch; color: var(--muted); line-height: 1.65; }
    @media (max-width: 800px) { .cols { grid-template-columns: 1fr; } }
  `,
})
export class Faq {
  protected readonly t = inject(I18n).t;
  protected readonly items = [1, 2, 3, 4, 5, 6] as const;
  protected question(n: number) {
    return `faq_q${n}` as 'faq_q1';
  }
  protected answer(n: number) {
    return `faq_a${n}` as 'faq_a1';
  }
}
