import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { SecondFactorMethod, TotpSetup } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { AuthService, SecondStep, StaffStep } from '../../core/auth/auth-service';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { PasswordField } from '../../shared/password-field';
import { QrCode } from '../../shared/qr-code';
import { emailRule, safeReturnUrl } from '../../shared/validators';

/**
 * W03: sign in (stories A-03 and A-04). A person who turned on two-step verification then picks the method
 * (authenticator app or a code sent by email) and enters the code.
 */
@Component({
  selector: 'app-sign-in',
  imports: [ReactiveFormsModule, RouterLink, PasswordField, QrCode],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page split">
      <div class="intro">
        <h1>{{ second() || staff() ? t('second_title') : t('signin_title') }}</h1>
        <p class="muted measure lead">{{ second() || staff() ? t('second_lead') : t('signin_lead') }}</p>
      </div>
      @if (staff(); as st) {
        <form class="stack side" id="staff-step" [formGroup]="codeForm" (ngSubmit)="submitStaff(st)" novalidate>
          @if (st.staff === 'enrol') {
            <p class="hint">{{ t('staff_enrol_lead') }}</p>
            @if (setup(); as s) {
              <h2>{{ t('sf_qr_title') }}</h2>
              <p class="muted">{{ t('sf_qr_hint') }}</p>
              <app-qr-code [text]="s.otpauthUri" [label]="t('sf_qr_alt')" />
              <div class="field">
                <span class="label">{{ t('sf_secret_label') }}</span>
                <code class="secret" id="staff-secret" dir="ltr">{{ spaced(s.secret) }}</code>
              </div>
              <p class="muted">{{ t('sf_confirm_hint') }}</p>
            }
          } @else {
            <p class="hint">{{ t('second_totp_hint') }}</p>
          }
          @if (st.staff === 'code' || setup()) {
            <div class="field">
              <label for="staff-code">{{ t('second_code_label') }}</label>
              <input id="staff-code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" [class.invalid]="submitted() && codeForm.controls.code.invalid" />
            </div>
            <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
              {{ busy() ? t('working') : t(st.staff === 'enrol' ? 'sf_confirm' : 'second_verify') }}
            </button>
          }
          @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
          <p class="small center"><a href="#" (click)="$event.preventDefault(); backToPassword()">{{ t('second_back') }}</a></p>
        </form>
      } @else if (second(); as step) {
        <form class="stack side" id="second-step" [formGroup]="codeForm" (ngSubmit)="verify(step)" novalidate>
          @if (step.methods.length > 1) {
            <div class="field">
              <span class="label" id="method-label">{{ t('second_method') }}</span>
              <div class="row" role="radiogroup" aria-labelledby="method-label">
                @for (m of step.methods; track m) {
                  <button type="button" role="radio" class="chip" [attr.aria-checked]="method() === m"
                          (click)="choose(m)">{{ t(m === 'TOTP' ? 'method_totp' : 'method_email') }}</button>
                }
              </div>
            </div>
          }
          @if (method() === 'EMAIL') {
            <p class="hint">{{ t('second_email_hint') }}</p>
            <div>
              <button type="button" class="btn" id="send-code" (click)="sendCode(step)" [disabled]="busy() || cooldown() > 0">
                {{ cooldown() > 0 ? t('second_resend_in', { n: cooldown() }) : t(sent() ? 'second_resend' : 'second_send_code') }}
              </button>
            </div>
            @if (sent()) { <div class="alert ok" role="status">{{ t('second_code_sent') }}</div> }
          } @else {
            <p class="hint">{{ t('second_totp_hint') }}</p>
          }
          @if (method() === 'TOTP' || sent()) {
            <div class="field">
              <label for="code">{{ t('second_code_label') }}</label>
              <input id="code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" [class.invalid]="submitted() && codeForm.controls.code.invalid" />
              @if (submitted() && codeForm.controls.code.invalid) { <span class="error-text">{{ t('second_code_label') }}</span> }
            </div>
            <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
              {{ busy() ? t('working') : t('second_verify') }}
            </button>
          }
          @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
          <p class="small center"><a href="#" (click)="$event.preventDefault(); backToPassword()">{{ t('second_back') }}</a></p>
        </form>
      } @else {
      <form class="stack side" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <div class="field">
          <label for="email">{{ t('email') }}</label>
          <input id="email" type="email" class="input" formControlName="email" autocomplete="email"
                 [class.invalid]="submitted() && form.controls.email.invalid" />
          @if (submitted() && form.controls.email.invalid) { <span class="error-text">{{ t('err_email') }}</span> }
        </div>
        <div class="field">
          <label for="password">{{ t('password') }}</label>
          <app-password-field inputId="password" [control]="form.controls.password"
                              [invalid]="submitted() && form.controls.password.invalid" />
          @if (submitted() && form.controls.password.invalid) { <span class="error-text">{{ t('err_required') }}</span> }
          <div class="between">
            <span class="hint">{{ t('attempts_note') }}</span>
            <a routerLink="/forgot-password" class="small">{{ t('forgot_link') }}</a>
          </div>
        </div>
        <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
          {{ busy() ? t('working') : t('sign_in') }}
        </button>
        @if (error()) {
          <div class="alert error" role="alert">
            {{ error() }}
            @if (unconfirmed()) {
              <a [routerLink]="['/check-your-email']" [queryParams]="{ email: form.controls.email.value }">{{ t('check_resend') }}</a>
            }
          </div>
        }
        <p class="small center">{{ t('new_to_lanci') }}&nbsp;<a routerLink="/sign-up">{{ t('create_account') }}</a></p>
      </form>
      }
    </main>
  `,
  styles: `
    .secret { display: block; padding: 10px 12px; background: #fff; border: 1px solid var(--rule); letter-spacing: 0.08em; word-break: break-all; user-select: all; }
    .split { display: grid; grid-template-columns: 1fr 1fr; gap: 56px; align-items: start; max-width: 900px; }
    .intro h1 { margin-bottom: 14px; font-size: clamp(40px, 6vw, 68px); }
    .side { padding-inline-start: 48px; border-inline-start: 1px solid var(--rule); }
    @media (max-width: 800px) { .split { grid-template-columns: 1fr; gap: 24px; } .side { padding-inline-start: 0; border-inline-start: 0; } }
    .between { display: flex; justify-content: space-between; gap: 12px; align-items: flex-start; }
    .between .hint { flex: 1; }
    .code { letter-spacing: 0.4em; font-size: 22px; text-align: center; max-width: 220px; }
    .row { display: flex; flex-wrap: wrap; gap: 8px; }
  `,
})
export class SignIn {
  readonly returnUrl = input<string | null>(null);

  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly busy = signal(false);
  protected readonly submitted = signal(false);
  protected readonly error = signal('');
  protected readonly unconfirmed = signal(false);

  /** A team member signing in: the authenticator code to enter, or (first time) the app to set up. */
  protected readonly staff = signal<StaffStep | null>(null);
  protected readonly setup = signal<TotpSetup | null>(null);
  private readonly store = inject(AuthStore);

  /** Set once the password was right and the person turned two-step verification on. */
  protected readonly second = signal<SecondStep | null>(null);
  protected readonly method = signal<SecondFactorMethod>('EMAIL');
  protected readonly sent = signal(false);
  protected readonly cooldown = signal(0);
  private timer: ReturnType<typeof setInterval> | undefined;

  protected readonly codeForm = new FormGroup({
    code: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/^\d{6}$/)] }),
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stopTimer());
  }

  protected readonly form = new FormGroup({
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, emailRule] }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    this.error.set('');
    this.unconfirmed.set(false);
    if (this.form.invalid) {
      return;
    }
    this.busy.set(true);
    const { email, password } = this.form.getRawValue();
    try {
      const step = await this.auth.signIn(email, password);
      if (step && 'staff' in step) {
        await this.startStaffStep(step);
        return;
      }
      if (step) {
        this.startSecondStep(step);
        return;
      }
      await this.router.navigateByUrl(this.landing());
    } catch (e) {
      const described = describe(e, this.i18n);
      this.error.set(described.message);
      this.unconfirmed.set(described.code === 'EMAIL_NOT_CONFIRMED');
    } finally {
      this.busy.set(false);
    }
  }

  protected choose(method: SecondFactorMethod): void {
    this.method.set(method);
    this.error.set('');
    this.codeForm.reset();
    this.submitted.set(false);
  }

  protected async sendCode(step: SecondStep): Promise<void> {
    this.error.set('');
    this.busy.set(true);
    try {
      const answer = await this.auth.sendSecondStepCode(step.challengeToken);
      this.sent.set(true);
      this.countdown(answer.resendAfterSeconds);
    } catch (e) {
      const problem = problemOf(e);
      if (problem.code === 'RATE_LIMITED' && problem.retryAfterSeconds && problem.retryAfterSeconds <= 120) {
        this.countdown(problem.retryAfterSeconds);
      }
      this.fail(e);
    } finally {
      this.busy.set(false);
    }
  }

  protected async verify(step: SecondStep): Promise<void> {
    this.submitted.set(true);
    this.error.set('');
    if (this.codeForm.invalid) {
      return;
    }
    this.busy.set(true);
    try {
      await this.auth.verifySecondStep(step.challengeToken, this.method(), this.codeForm.controls.code.value);
      await this.router.navigateByUrl(this.landing());
    } catch (e) {
      this.fail(e);
    } finally {
      this.busy.set(false);
    }
  }

  /** The code (or, the first time, the first code of the new app) finishes the team member's sign-in. */
  protected async submitStaff(step: StaffStep): Promise<void> {
    this.submitted.set(true);
    this.error.set('');
    if (this.codeForm.invalid) {
      return;
    }
    this.busy.set(true);
    const code = this.codeForm.controls.code.value;
    try {
      if (step.staff === 'enrol') {
        await this.auth.activateStaffTotp(step.enrolmentToken, code);
      } else {
        const { email, password } = this.form.getRawValue();
        await this.auth.signIn(email, password, code);
      }
      await this.router.navigateByUrl(this.landing());
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
      this.codeForm.controls.code.reset('');
    } finally {
      this.busy.set(false);
    }
  }

  protected spaced(secret: string): string {
    return secret.replace(/(.{4})/g, '$1 ').trim();
  }

  /** Where to go after signing in: the page asked for, else the back office for the team, else the account. */
  private landing(): string {
    const asked = this.returnUrl();
    if (asked) {
      return safeReturnUrl(asked);
    }
    return this.store.user()?.mfa ? '/admin/dashboard' : safeReturnUrl(null);
  }

  private async startStaffStep(step: StaffStep): Promise<void> {
    this.staff.set(step);
    this.setup.set(null);
    this.submitted.set(false);
    this.codeForm.reset();
    if (step.staff === 'enrol') {
      this.setup.set(await this.auth.startStaffTotp(step.enrolmentToken));
    }
  }

  protected backToPassword(): void {
    this.staff.set(null);
    this.setup.set(null);
    this.leaveSecondStep();
    this.form.controls.password.reset('');
    this.error.set('');
  }

  private startSecondStep(step: SecondStep): void {
    this.second.set(step);
    this.method.set(step.preferred);
    this.sent.set(false);
    this.submitted.set(false);
    this.codeForm.reset();
  }

  private leaveSecondStep(): void {
    this.stopTimer();
    this.second.set(null);
    this.cooldown.set(0);
    this.sent.set(false);
  }

  /** An expired or unknown verification cannot be continued: back to the password, with the reason. */
  private fail(e: unknown): void {
    const code = problemOf(e).code;
    if (code === 'TOKEN_EXPIRED' || code === 'TOKEN_INVALID') {
      this.leaveSecondStep();
      this.error.set(this.t('err_second_expired'));
      return;
    }
    this.error.set(describe(e, this.i18n).message);
    this.codeForm.controls.code.reset('');
  }

  private countdown(seconds: number): void {
    this.stopTimer();
    this.cooldown.set(seconds);
    this.timer = setInterval(() => {
      this.cooldown.update((n) => Math.max(0, n - 1));
      if (this.cooldown() === 0) {
        this.stopTimer();
      }
    }, 1000);
  }

  private stopTimer(): void {
    if (this.timer !== undefined) {
      clearInterval(this.timer);
      this.timer = undefined;
    }
  }
}
