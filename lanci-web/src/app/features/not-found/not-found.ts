import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { I18n } from '../../core/i18n/i18n';

/** Shown for any address that matches no route. */
@Component({
  selector: 'app-not-found',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page nf">
      <p class="code" aria-hidden="true">404</p>
      <h1>{{ t('nf_title') }}</h1>
      <p class="muted">{{ t('nf_body') }}</p>
      <div class="row">
        <a class="btn btn-primary" routerLink="/">{{ t('nf_home') }}</a>
        <a class="btn" routerLink="/opportunities">{{ t('nf_browse') }}</a>
      </div>
    </main>
  `,
  styles: `
    .nf { display: grid; gap: 16px; justify-items: start; padding-block: 72px 96px; }
    .code { font: 600 clamp(88px, 16vw, 180px) / 0.9 var(--display); letter-spacing: -0.04em; color: var(--blue); }
    .nf .row { margin-top: 8px; }
  `,
})
export class NotFound {
  protected readonly t = inject(I18n).t;
}
