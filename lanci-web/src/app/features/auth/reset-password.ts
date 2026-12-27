import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { PasswordField } from '../../shared/password-field';
import { errorKey, passwordRules } from '../../shared/validators';

/** The page the reset link opens: choose a new password (story A-04). */
@Component({
  selector: 'app-reset-password',
  imports: [ReactiveFormsModule, RouterLink, PasswordField],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page center">
      <form class="sheet stack box" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <h1 class="title">{{ t('reset_title') }}</h1>
        @if (done()) {
          <div class="alert ok" role="status">{{ t('reset_done') }}</div>
          <a routerLink="/sign-in" class="btn btn-primary btn-block">{{ t('sign_in') }}</a>
        } @else {
          <div class="field">
            <label for="password">{{ t('new_password') }}</label>
            <app-password-field inputId="password" [control]="password" autocomplete="new-password"
                                [invalid]="submitted() && password.invalid" />
            @if (submitted() && password.invalid) { <span class="error-text">{{ t(errorKey(password) ?? 'err_required') }}</span> }
            @else { <span class="hint">{{ t('password_hint') }}</span> }
          </div>
          @if (error()) {
            <div class="alert error" role="alert">
              {{ error() }} <a routerLink="/forgot-password">{{ t('send_link') }}</a>
            </div>
          }
          <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
            {{ busy() ? t('working') : t('reset_button') }}
          </button>
        }
      </form>
    </main>
  `,
  styles: `
    .box { width: 100%; max-width: 420px; margin-top: 24px; }
    .title { font-size: 26px; margin: 0; }
  `,
})
export class ResetPassword implements OnInit {
  readonly token = input('');

  private readonly api = inject(AuthApi);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  private link = '';
  protected readonly t = this.i18n.t;
  protected readonly errorKey = errorKey;
  protected readonly password = new FormControl('', { nonNullable: true, validators: passwordRules });
  /** The form needs a group, or the browser submits it the old way and nothing is sent. */
  protected readonly form = new FormGroup({ password: this.password });
  protected readonly busy = signal(false);
  protected readonly submitted = signal(false);
  protected readonly done = signal(false);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    this.link = this.token();
    // keep the one-time token out of the address bar and the browser history
    await this.router.navigate([], { replaceUrl: true, queryParams: {} });
  }

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    this.error.set('');
    if (this.password.invalid) {
      return;
    }
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.resetPassword(this.link, this.password.value));
      this.done.set(true);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
