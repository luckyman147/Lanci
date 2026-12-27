import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../../core/i18n/i18n';
import { Reveal } from './reveal';

/** The two sides of the marketplace, said plainly, side by side. No pictures: the board above is the picture. */
@Component({
  selector: 'app-two-sides',
  imports: [RouterLink, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sec">
      <div class="page">
        <div class="sides">
          <article appReveal>
            <h2>{{ t('ts_s_h') }}</h2>
            <p>{{ t('ts_s_p') }}</p>
            <a class="btn btn-primary" routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ t('signup_as_student') }}</a>
          </article>
          <article [appReveal]="120">
            <h2>{{ t('ts_b_h') }}</h2>
            <p>{{ t('ts_b_p') }}</p>
            <a class="btn" routerLink="/sign-up" [queryParams]="{ role: 'BUSINESS' }">{{ t('signup_as_business') }}</a>
          </article>
        </div>
        <p class="note" appReveal>{{ t('ts_note') }}</p>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; background: #fff; }
    .sides { display: grid; grid-template-columns: 1fr 1fr; }
    article { display: grid; align-content: start; justify-items: start; gap: 22px; padding-inline-end: clamp(20px, 5vw, 72px); }
    article + article { padding-inline: clamp(20px, 5vw, 72px) 0; border-inline-start: 1px solid var(--rule); }
    h2 { font: 600 clamp(44px, 7vw, 88px) / 0.95 var(--display); letter-spacing: -0.02em; margin: 0; }
    p { margin: 0; max-width: 44ch; font-size: 17px; line-height: 1.65; color: var(--muted); }
    .note { margin-top: 64px; padding-top: 20px; border-top: 1px solid var(--rule); max-width: none; font-size: 14.5px; }
    @media (max-width: 800px) {
      .sides { grid-template-columns: 1fr; gap: 56px; }
      article, article + article { padding-inline: 0; border-inline-start: 0; }
      article + article { padding-top: 40px; border-top: 1px solid var(--rule); }
      .note { margin-top: 48px; }
    }
  `,
})
export class TwoSides {
  protected readonly t = inject(I18n).t;
}
