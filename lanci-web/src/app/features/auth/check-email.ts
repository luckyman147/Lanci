import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthApi } from '../../core/api/auth-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { firstValueFrom } from 'rxjs';

/** After sign-up: tells the user to open the link, and lets them ask for another one. */
@Component({
  selector: 'app-check-email',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page center">
      <section class="sheet stack box">
        <h1 class="title">{{ t('check_title') }}</h1>
        <p class="muted">{{ t('check_body', { email: email() }) }}</p>
        @if (sent()) { <div class="alert ok" role="status">{{ t('check_resent') }}</div> }
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        <button class="btn btn-quiet btn-block" type="button" (click)="resend()" [disabled]="busy() || !email()">
          {{ busy() ? t('working') : t('check_resend') }}
        </button>
        <p class="small center"><a routerLink="/sign-in">{{ t('back_to_sign_in') }}</a></p>
      </section>
    </main>
  `,
  styles: `
    .box { width: 100%; max-width: 440px; margin-top: 24px; }
    .title { font-size: 26px; margin: 0; }
  `,
})
export class CheckEmail {
  readonly email = input('');

  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly busy = signal(false);
  protected readonly sent = signal(false);
  protected readonly error = signal('');

  protected async resend(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.resendConfirmation(this.email()));
      this.sent.set(true);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
