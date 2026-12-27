import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

type State = 'working' | 'ok' | 'expired' | 'invalid';

/** The page the confirmation link opens (story A-02). */
@Component({
  selector: 'app-confirm-email',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page center">
      <section class="sheet stack box">
        <h1 class="title">{{ t('confirm_title') }}</h1>
        @switch (state()) {
          @case ('working') { <div class="row"><span class="spinner"></span><span class="muted">{{ t('confirm_working') }}</span></div> }
          @case ('ok') {
            <div class="alert ok" role="status">{{ t('confirm_ok') }}</div>
            <a routerLink="/sign-in" class="btn btn-primary btn-block">{{ t('sign_in') }}</a>
          }
          @case ('expired') {
            <div class="alert error" role="alert">{{ t('confirm_expired') }}</div>
            <a routerLink="/sign-in" class="btn btn-block">{{ t('sign_in') }}</a>
          }
          @default {
            <div class="alert error" role="alert">{{ t('confirm_invalid') }}</div>
            <a routerLink="/sign-in" class="btn btn-block">{{ t('sign_in') }}</a>
          }
        }
      </section>
    </main>
  `,
  styles: `
    .box { width: 100%; max-width: 440px; margin-top: 24px; }
    .title { font-size: 26px; margin: 0; }
  `,
})
export class ConfirmEmail implements OnInit {
  readonly token = input('');

  private readonly api = inject(AuthApi);
  private readonly router = inject(Router);
  protected readonly t = inject(I18n).t;
  protected readonly state = signal<State>('working');

  async ngOnInit(): Promise<void> {
    const token = this.token();
    // take the one-time token out of the address bar and the browser history
    await this.router.navigate([], { replaceUrl: true, queryParams: {} });
    if (!token) {
      this.state.set('invalid');
      return;
    }
    try {
      await firstValueFrom(this.api.confirmEmail(token));
      this.state.set('ok');
    } catch (e) {
      this.state.set(problemOf(e).code === 'TOKEN_EXPIRED' ? 'expired' : 'invalid');
    }
  }
}
