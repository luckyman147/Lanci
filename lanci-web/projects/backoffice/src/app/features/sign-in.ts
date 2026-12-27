import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';

type Step = 'password' | 'code' | 'enrol';

/** O01: sign in in two steps. A team member's first sign-in also sets up the authenticator app. */
@Component({
  selector: 'bo-sign-in',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="wrap">
      <form class="card stack" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <div class="brand">
          <span class="logo"><img src="logo.png" alt="LANCI" height="30" /></span>
          <span class="tag team">Back office · team only</span>
        </div>
        <h1>Sign in</h1>

        <div class="field">
          <label for="email">Work email</label>
          <input id="email" type="email" class="input" formControlName="email" autocomplete="username" />
        </div>
        <div class="field">
          <label for="password">Password</label>
          <input id="password" type="password" class="input" formControlName="password" autocomplete="current-password" />
        </div>

        @if (step() === 'enrol') {
          <section class="step stack" aria-live="polite">
            <strong>Set up your authenticator app</strong>
            <p class="small">Add this key to Google Authenticator, Authy or a similar app, then enter the 6-digit code it shows.</p>
            <code class="secret">{{ secret() }}</code>
            <a class="small" [href]="uri()">Open in an authenticator app on this device</a>
          </section>
        }
        @if (step() !== 'password') {
          <section class="step stack">
            <div class="field">
              <label for="code"><strong>Step 2: security code</strong></label>
              <span class="small">Open your authenticator app and enter the 6-digit code.</span>
              <input id="code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" placeholder="000000" />
            </div>
          </section>
        }

        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
          {{ busy() ? 'Working…' : step() === 'password' ? 'Continue' : 'Sign in' }}
        </button>
        <p class="small centre">Sessions end after 30 minutes without activity.</p>
      </form>
    </main>
  `,
  styles: `
    .wrap { min-height: 100vh; display: grid; place-items: center; padding: 24px;
      background: radial-gradient(1200px 600px at 70% 110%, #1b2260 0%, var(--navy) 60%); }
    .card { width: 100%; max-width: 420px; background: #fff; border-radius: var(--r-sheet); padding: 32px; }
    .brand { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
    .logo { background: var(--navy); border-radius: var(--r-field); padding: 8px 12px; display: inline-flex; }
    .team { background: #efe8ff; color: #5b2bb6; }
    .step { background: #f5f8ff; border: 1px solid #dbe4fb; border-radius: var(--r-field); padding: 14px; }
    .code { font-size: 22px; letter-spacing: 0.35em; text-align: center; font-weight: 600; }
    .secret { display: block; background: #fff; border: 1px solid var(--rule); border-radius: var(--r-field); padding: 10px;
      font-size: 15px; letter-spacing: 0.08em; word-break: break-all; user-select: all; }
    .centre { text-align: center; }
  `,
})
export class SignIn {
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected readonly step = signal<Step>('password');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly secret = signal('');
  protected readonly uri = signal('');
  private enrolmentToken = '';

  protected readonly form = new FormGroup({
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.email] }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    code: new FormControl('', { nonNullable: true }),
  });

  protected async submit(): Promise<void> {
    const { email, password, code } = this.form.getRawValue();
    this.error.set('');
    if (this.form.controls.email.invalid || !password) {
      this.error.set('Enter your work email and password.');
      return;
    }
    if (this.step() !== 'password' && !/^\d{6}$/.test(code)) {
      this.error.set('The security code has 6 digits.');
      return;
    }
    this.busy.set(true);
    try {
      if (this.step() === 'enrol') {
        await this.session.activateAuthenticator(this.enrolmentToken, code);
        await this.router.navigateByUrl('/admin/dashboard');
      } else {
        await this.next(await this.session.signIn(email, password, this.step() === 'code' ? code : undefined));
      }
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }

  private async next(result: Awaited<ReturnType<Session['signIn']>>): Promise<void> {
    if (result.kind === 'signed-in') {
      await this.router.navigateByUrl('/admin/dashboard');
    } else if (result.kind === 'code') {
      this.step.set('code');
    } else {
      this.enrolmentToken = result.enrolmentToken;
      const setup = await this.session.setupAuthenticator(result.enrolmentToken);
      this.secret.set(setup.secret);
      this.uri.set(setup.otpauthUri);
      this.step.set('enrol');
    }
  }
}
