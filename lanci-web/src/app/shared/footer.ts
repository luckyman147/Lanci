import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthStore } from '../core/auth/auth-store';
import { I18n } from '../core/i18n/i18n';
import { Logo } from './logo';

/** The dark wavy footer closing every page. */
@Component({
  selector: 'app-footer',
  imports: [RouterLink, Logo],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <footer class="foot">
      <div class="inner">
        <div class="stack brand">
          <app-logo />
          <p class="blurb">{{ t('footer_blurb') }}</p>
        </div>
        <nav class="links" aria-label="LANCI">
          <a routerLink="/" fragment="how">{{ t('nav_how') }}</a>
          @if (!store.signedIn()) {
            <a routerLink="/sign-in">{{ t('sign_in') }}</a>
            <a routerLink="/sign-up">{{ t('create_account') }}</a>
          } @else {
            <a routerLink="/app/account">{{ t('settings_title') }}</a>
          }
        </nav>
      </div>
      <p class="copy">© 2026 LANCI</p>
    </footer>
  `,
  styles: `
    .foot { background: var(--navy); color: #cbd2ea; padding: 44px 24px 28px; }
    .inner { max-width: 1080px; margin-inline: auto; display: flex; justify-content: space-between; gap: 32px; flex-wrap: wrap; }
    .brand { max-width: 360px; }
    .blurb { color: #aab3d4; line-height: 1.55; }
    .links { display: grid; gap: 10px; align-content: start; }
    .links a { color: #fff; font-weight: 500; }
    .copy { max-width: 1080px; margin: 28px auto 0; font-size: 12.5px; color: #8e98c0; }
  `,
})
export class Footer {
  protected readonly t = inject(I18n).t;
  protected readonly store = inject(AuthStore);
}
