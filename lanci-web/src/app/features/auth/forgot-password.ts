import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { emailRule } from '../../shared/validators';

/** Ask for a reset link (story A-04). The answer is the same whether or not the account exists. */
@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page center">
      <form class="sheet stack box" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <div>
          <h1 class="title">{{ t('forgot_title') }}</h1>
          <p class="muted">{{ t('forgot_lead') }}</p>
        </div>
        @if (done()) {
          <div class="alert ok" role="status">{{ t('forgot_done') }}</div>
        } @else {
          <div class="field">
            <label for="email">{{ t('email') }}</label>
            <input id="email" type="email" class="input" [formControl]="email" autocomplete="email"
                   [class.invalid]="submitted() && email.invalid" />
            @if (submitted() && email.invalid) { <span class="error-text">{{ t('err_email') }}</span> }
          </div>
          @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
          <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
            {{ busy() ? t('working') : t('send_link') }}
          </button>
        }
        <p class="small center"><a routerLink="/sign-in">{{ t('back_to_sign_in') }}</a></p>
      </form>
    </main>
  `,
  styles: `
    .box { width: 100%; max-width: 420px; margin-top: 24px; }
    .title { font-size: 26px; margin: 0 0 4px; }
  `,
})
export class ForgotPassword {
  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly email = new FormControl('', { nonNullable: true, validators: [Validators.required, emailRule] });
  /** The form needs a group, or the browser submits it the old way and nothing is sent. */
  protected readonly form = new FormGroup({ email: this.email });
  protected readonly busy = signal(false);
  protected readonly submitted = signal(false);
  protected readonly done = signal(false);
  protected readonly error = signal('');

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    if (this.email.invalid) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.forgotPassword(this.email.value));
      this.done.set(true);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
