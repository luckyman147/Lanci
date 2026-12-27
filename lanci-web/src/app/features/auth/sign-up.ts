import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { SelfServiceRole } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { AuthService } from '../../core/auth/auth-service';
import { I18n } from '../../core/i18n/i18n';
import { PasswordField } from '../../shared/password-field';
import { TERMS_VERSION, emailRule, errorKey, mustBeTrue, passwordRules } from '../../shared/validators';

/** W02: create an account (stories A-01 and A-02). */
@Component({
  selector: 'app-sign-up',
  imports: [ReactiveFormsModule, RouterLink, PasswordField],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page grid">
      <section class="stack intro">
        <div>
          <h1>{{ t('signup_title') }}</h1>
          <p class="muted measure lead">{{ t('signup_lead') }}</p>
        </div>
        <div class="roles" role="radiogroup">
          @for (r of roles; track r.value) {
            <button type="button" role="radio" class="choice" [class.selected]="role() === r.value"
                    [attr.aria-checked]="role() === r.value" (click)="role.set(r.value)">
              @if (role() === r.value) { <span class="mark">{{ t('role_selected') }}</span> }
              <strong>{{ t(r.title) }}</strong>
              <span class="body">{{ t(r.body) }}</span>
            </button>
          }
        </div>
        @if (role() === 'STUDENT') {
          <div class="alert warn">{{ t('signup_notice') }}</div>
        }
      </section>

      <form class="stack side" [formGroup]="form" (ngSubmit)="submit()" novalidate>
        <h2>{{ t('your_details') }}</h2>
        <div class="names">
          <div class="field">
            <label for="firstName">{{ t('first_name') }}</label>
            <input id="firstName" class="input" formControlName="firstName" autocomplete="given-name" [class.invalid]="bad('firstName')" />
            @if (bad('firstName')) { <span class="error-text">{{ t('err_required') }}</span> }
          </div>
          <div class="field">
            <label for="lastName">{{ t('last_name') }}</label>
            <input id="lastName" class="input" formControlName="lastName" autocomplete="family-name" [class.invalid]="bad('lastName')" />
            @if (bad('lastName')) { <span class="error-text">{{ t('err_required') }}</span> }
          </div>
        </div>
        <div class="field">
          <label for="email">{{ t('email') }}</label>
          <input id="email" type="email" class="input" formControlName="email" autocomplete="email" [class.invalid]="bad('email')" />
          @if (bad('email')) { <span class="error-text">{{ message('email') }}</span> }
        </div>
        <div class="field">
          <label for="password">{{ t('password') }}</label>
          <app-password-field inputId="password" [control]="form.controls.password" autocomplete="new-password" [invalid]="bad('password')" />
          @if (bad('password')) { <span class="error-text">{{ message('password') }}</span> }
          @else { <span class="hint">{{ t('password_hint') }}</span> }
        </div>
        <label class="checkbox">
          <input type="checkbox" formControlName="terms" />
          <span>{{ t('accept_terms') }}</span>
        </label>
        @if (bad('terms')) { <span class="error-text">{{ t('err_terms') }}</span> }
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        <button class="btn btn-primary btn-block" type="submit" [disabled]="busy()">
          {{ busy() ? t('working') : t('create_my_account') }}
        </button>
        <p class="small center">{{ t('have_account') }}&nbsp;<a routerLink="/sign-in">{{ t('sign_in') }}</a></p>
      </form>
    </main>
  `,
  styles: `
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 40px; align-items: start; max-width: 900px; }
    .intro p { margin: 0; }
    .roles { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .intro h1 { margin-bottom: 14px; font-size: clamp(40px, 6vw, 68px); }
    .side { padding-inline-start: 40px; border-inline-start: 1px solid var(--rule); }
    .choice { text-align: start; display: grid; gap: 6px; cursor: pointer; font: inherit; padding: 18px; position: relative;
      background: transparent; border: 0; border-top: 2px solid var(--rule); border-radius: 0; color: var(--ink); padding-inline: 0; }
    .choice:hover { border-top-color: #aeb7d3; }
    .choice strong { font-family: var(--display); font-size: 16px; font-weight: 600; }
    .choice .body { font-size: 13px; color: var(--muted); }
    .choice.selected { border-top-color: var(--blue); }
    .choice .mark { order: 3; margin-top: 4px; font-size: 12px; font-weight: 600; color: var(--blue-dark); }
    .names { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    @media (max-width: 800px) { .grid, .roles, .names { grid-template-columns: 1fr; } .side { padding-inline-start: 0; border-inline-start: 0; } }
  `,
})
export class SignUp implements OnInit {
  /** From the home page links: ?role=STUDENT or ?role=BUSINESS. */
  readonly roleParam = input<string>('', { alias: 'role' });

  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly role = signal<SelfServiceRole>('STUDENT');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  private readonly serverFields = signal<Record<string, string>>({});
  private readonly submitted = signal(false);

  protected readonly roles = [
    { value: 'STUDENT', title: 'role_student', body: 'role_student_desc' },
    { value: 'BUSINESS', title: 'role_business', body: 'role_business_desc' },
  ] as const;

  protected readonly form = new FormGroup({
    firstName: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    lastName: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    email: new FormControl('', { nonNullable: true, validators: [Validators.required, emailRule] }),
    password: new FormControl('', { nonNullable: true, validators: passwordRules }),
    terms: new FormControl(false, { nonNullable: true, validators: [mustBeTrue] }),
  });

  ngOnInit(): void {
    if (this.roleParam() === 'BUSINESS' || this.roleParam() === 'STUDENT') {
      this.role.set(this.roleParam() as SelfServiceRole);
    }
  }

  protected bad(name: 'firstName' | 'lastName' | 'email' | 'password' | 'terms'): boolean {
    const control = this.form.controls[name];
    return (this.submitted() || control.touched) && (control.invalid || !!this.serverFields()[name]);
  }

  protected message(name: 'email' | 'password'): string {
    return this.serverFields()[name] ?? this.t(errorKey(this.form.controls[name]) ?? 'err_required');
  }

  protected async submit(): Promise<void> {
    this.submitted.set(true);
    this.error.set('');
    this.serverFields.set({});
    if (this.form.invalid) {
      return;
    }
    this.busy.set(true);
    const v = this.form.getRawValue();
    try {
      await this.auth.register({
        firstName: v.firstName, lastName: v.lastName, email: v.email, password: v.password,
        role: this.role(), locale: this.i18n.lang(), termsVersion: TERMS_VERSION, termsAccepted: v.terms,
      });
      await this.router.navigate(['/check-your-email'], { queryParams: { email: v.email } });
    } catch (e) {
      const described = describe(e, this.i18n);
      this.serverFields.set(described.fields);
      this.error.set(described.message);
    } finally {
      this.busy.set(false);
    }
  }
}
