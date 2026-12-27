import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../../core/i18n/i18n';
import { Reveal } from './reveal';

/** The one promise LANCI makes to businesses, as a statement, and what it means for the student's documents. */
@Component({
  selector: 'app-verification-statement',
  imports: [RouterLink, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sec dark">
      <div class="page">
        <h2 appReveal>{{ t('vs_h') }}</h2>
        <div class="cols">
          <div appReveal>
            <p class="lead">{{ t('vs_p') }}</p>
            <a class="btn btn-primary" routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ t('ver_cta') }}</a>
          </div>
          <ul class="facts" [appReveal]="120">
            <li>{{ t('vs_f1') }}</li>
            <li>{{ t('vs_f2') }}</li>
            <li>{{ t('vs_f3') }}</li>
          </ul>
        </div>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; }
    h2 { font: 600 clamp(38px, 6.2vw, 82px) / 1 var(--display); letter-spacing: -0.02em; max-width: 13em; margin: 0 0 clamp(36px, 6vw, 72px); }
    .cols { display: grid; grid-template-columns: 1fr 1fr; gap: clamp(32px, 6vw, 96px); align-items: start; }
    .lead { margin-bottom: 26px; }
    .facts { list-style: none; margin: 0; padding: 0; border-top: 1px solid rgba(255, 255, 255, 0.28); }
    .facts li { padding: 18px 0; border-bottom: 1px solid rgba(255, 255, 255, 0.28); font-size: 19px; line-height: 1.4; color: #fff; }
    @media (max-width: 800px) { .cols { grid-template-columns: 1fr; } }
  `,
})
export class VerificationStatement {
  protected readonly t = inject(I18n).t;
}
