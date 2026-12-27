import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthStore } from '../../../core/auth/auth-store';
import { I18n } from '../../../core/i18n/i18n';
import { Reveal } from './reveal';

/** The last word: one line, two buttons (or the board, for someone who already has an account). */
@Component({
  selector: 'app-final-cta',
  imports: [RouterLink, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sec dark">
      <div class="page" appReveal>
        <h2>{{ t('cta_title') }}</h2>
        <p class="lead">{{ t('cta_lead') }}</p>
        <div class="row">
          @if (!store.signedIn()) {
            <a class="btn btn-primary" routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ t('signup_as_student') }}</a>
            <a class="btn" routerLink="/sign-up" [queryParams]="{ role: 'BUSINESS' }">{{ t('signup_as_business') }}</a>
          } @else {
            <a class="btn btn-primary" routerLink="/opportunities">{{ t('stage3_cta') }}</a>
          }
        </div>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; }
    h2 { font: 600 clamp(38px, 6.2vw, 82px) / 1 var(--display); letter-spacing: -0.02em; margin: 0 0 16px; }
    .lead { margin-bottom: 32px; }
    .row { display: flex; gap: 12px; flex-wrap: wrap; }
    .btn:not(.btn-primary) { background: transparent; color: #fff; border-color: rgba(255, 255, 255, 0.4); }
    .btn:not(.btn-primary):hover { background: rgba(255, 255, 255, 0.1); }
  `,
})
export class FinalCta {
  protected readonly t = inject(I18n).t;
  protected readonly store = inject(AuthStore);
}
