import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { SecondFactorMethod, SecondFactorView, TotpSetup } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { QrCode } from '../../shared/qr-code';

type Mode = 'idle' | 'totp' | 'email' | 'disable';

const CODE = [Validators.required, Validators.pattern(/^\d{6}$/)];

/**
 * Account settings, security section: turn two-step verification on with an authenticator app (QR code, then a
 * first code) or with codes sent by email, choose which method is offered first, or turn it off again.
 */
@Component({
  selector: 'app-second-factor-settings',
  imports: [ReactiveFormsModule, QrCode],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="stack section" id="security" aria-labelledby="sf-title">
      <div class="head">
        <h2 id="sf-title">{{ t('sf_title') }}</h2>
        @if (view(); as v) {
          <span class="badge" [class.on]="v.enabled" id="sf-status">{{ t(v.enabled ? 'sf_status_on' : 'sf_status_off') }}</span>
        }
      </div>
      <p class="muted measure">{{ t('sf_lead') }}</p>

      @if (message()) { <div class="alert ok" role="status">{{ message() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

      @if (view(); as v) {
        @if (mode() === 'idle') {
          @if (!v.enabled) {
            <div class="row">
              <button type="button" class="btn btn-primary" id="sf-setup-app" (click)="startTotp()" [disabled]="busy()">{{ t('sf_setup_app') }}</button>
              <button type="button" class="btn" id="sf-setup-email" (click)="startEmail()" [disabled]="busy()">{{ t('sf_setup_email') }}</button>
            </div>
          } @else {
            @if (v.methods.length > 1) {
              <div class="field">
                <span class="label" id="sf-first">{{ t('sf_method_first') }}</span>
                <div class="row" role="radiogroup" aria-labelledby="sf-first">
                  @for (m of v.methods; track m) {
                    <button type="button" role="radio" class="chip" [attr.aria-checked]="v.method === m"
                            (click)="choose(m)" [disabled]="busy()">{{ label(m) }}</button>
                  }
                </div>
              </div>
            } @else {
              <p>{{ label(v.methods[0]) }}</p>
            }
            <p class="hint">{{ t('sf_fallback_note') }}</p>
            <div class="row">
              @if (!v.totpConfigured) {
                <button type="button" class="btn" id="sf-add-app" (click)="startTotp()" [disabled]="busy()">{{ t('sf_add_app') }}</button>
              }
              <button type="button" class="btn" id="sf-disable" (click)="startDisable(v)" [disabled]="busy()">{{ t('sf_disable') }}</button>
            </div>
          }
        }

        @if (mode() === 'totp' && setup(); as s) {
          <form class="stack panel" id="sf-totp-form" [formGroup]="codeForm" (ngSubmit)="confirmTotp()" novalidate>
            <h3>{{ t('sf_qr_title') }}</h3>
            <p class="muted">{{ t('sf_qr_hint') }}</p>
            <div class="qrrow">
              <app-qr-code [text]="s.otpauthUri" [label]="t('sf_qr_alt')" />
              <div class="field">
                <span class="label">{{ t('sf_secret_label') }}</span>
                <code class="secret" id="sf-secret" dir="ltr">{{ spaced(s.secret) }}</code>
              </div>
            </div>
            <p class="muted">{{ t('sf_confirm_hint') }}</p>
            <div class="field">
              <label for="sf-code">{{ t('second_code_label') }}</label>
              <input id="sf-code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" [class.invalid]="submitted() && codeForm.controls.code.invalid" />
            </div>
            <div class="row">
              <button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('sf_confirm') }}</button>
              <button class="btn" type="button" (click)="cancel()">{{ t('sf_cancel') }}</button>
            </div>
          </form>
        }

        @if (mode() === 'email') {
          <form class="stack panel" id="sf-email-form" [formGroup]="codeForm" (ngSubmit)="confirmEmail()" novalidate>
            <p class="muted">{{ t('sf_email_hint') }}</p>
            @if (sent()) { <div class="alert ok" role="status">{{ t('second_code_sent') }}</div> }
            <div class="field">
              <label for="sf-email-code">{{ t('second_code_label') }}</label>
              <input id="sf-email-code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code"
                     maxlength="6" [class.invalid]="submitted() && codeForm.controls.code.invalid" />
            </div>
            <div class="row">
              <button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('sf_confirm') }}</button>
              <button class="btn" type="button" id="sf-resend" (click)="sendEnableCode()" [disabled]="busy()">{{ t('second_resend') }}</button>
              <button class="btn" type="button" (click)="cancel()">{{ t('sf_cancel') }}</button>
            </div>
          </form>
        }

        @if (mode() === 'disable') {
          <form class="stack panel" id="sf-disable-form" [formGroup]="disableForm" (ngSubmit)="disable()" novalidate>
            <p class="muted">{{ t('sf_disable_hint') }}</p>
            @if (v.methods.length > 1) {
              <div class="row" role="radiogroup" [attr.aria-label]="t('second_method')">
                @for (m of v.methods; track m) {
                  <button type="button" role="radio" class="chip" [attr.aria-checked]="disableMethod() === m"
                          (click)="disableMethod.set(m)">{{ label(m) }}</button>
                }
              </div>
            }
            @if (disableMethod() === 'EMAIL') {
              <div>
                <button type="button" class="btn" id="sf-send-disable" (click)="sendDisableCode()" [disabled]="busy()">
                  {{ t(sent() ? 'second_resend' : 'second_send_code') }}
                </button>
              </div>
            }
            <div class="field">
              <label for="sf-password">{{ t('password') }}</label>
              <input id="sf-password" type="password" class="input" formControlName="password" autocomplete="current-password" />
            </div>
            <div class="field">
              <label for="sf-disable-code">{{ t('second_code_label') }}</label>
              <input id="sf-disable-code" class="input code" formControlName="code" inputmode="numeric" autocomplete="one-time-code" maxlength="6" />
            </div>
            <div class="row">
              <button class="btn btn-primary" type="submit" [disabled]="busy() || disableForm.invalid">{{ t('sf_disable_confirm') }}</button>
              <button class="btn" type="button" (click)="cancel()">{{ t('sf_cancel') }}</button>
            </div>
          </form>
        }
      }
    </section>
  `,
  styles: `
    :host { display: block; }
    #security { padding: 28px; }
    .head { display: flex; align-items: center; gap: 12px; }
    .badge { font-size: 12px; font-weight: 600; padding: 3px 10px; border: 1px solid var(--rule); border-radius: 999px; color: var(--muted); }
    .badge.on { color: #0e5c3b; border-color: #bfe3d1; background: #f4fbf7; }
    .row { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    .panel { padding: 20px; border: 1px solid var(--rule); background: var(--sheet); }
    .qrrow { display: flex; flex-wrap: wrap; gap: 24px; align-items: center; }
    .secret { display: block; padding: 10px 12px; background: #fff; border: 1px solid var(--rule); letter-spacing: 0.08em; word-break: break-all; user-select: all; }
    .code { letter-spacing: 0.4em; font-size: 20px; max-width: 220px; text-align: center; }
  `,
})
export class SecondFactorSettings implements OnInit {
  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly view = signal<SecondFactorView | null>(null);
  protected readonly mode = signal<Mode>('idle');
  protected readonly setup = signal<TotpSetup | null>(null);
  protected readonly sent = signal(false);
  protected readonly busy = signal(false);
  protected readonly submitted = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');
  protected readonly disableMethod = signal<SecondFactorMethod>('EMAIL');

  protected readonly codeForm = new FormGroup({
    code: new FormControl('', { nonNullable: true, validators: CODE }),
  });
  protected readonly disableForm = new FormGroup({
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    code: new FormControl('', { nonNullable: true, validators: CODE }),
  });

  constructor() {
    inject(DestroyRef).onDestroy(() => this.setup.set(null)); // the secret does not outlive the screen
  }

  ngOnInit(): void {
    void this.run(async () => this.view.set(await firstValueFrom(this.api.secondFactor())));
  }

  protected label(m: SecondFactorMethod): string {
    return this.t(m === 'TOTP' ? 'method_totp' : 'method_email');
  }

  /** Secret in groups of four letters, easier to type by hand. */
  protected spaced(secret: string): string {
    return secret.replace(/(.{4})/g, '$1 ').trim();
  }

  protected startTotp(): void {
    void this.run(async () => {
      this.setup.set(await firstValueFrom(this.api.startTotp()));
      this.open('totp');
    });
  }

  protected confirmTotp(): void {
    if (!this.codeValid()) {
      return;
    }
    void this.run(async () => {
      this.view.set(await firstValueFrom(this.api.confirmTotp(this.codeForm.controls.code.value)));
      this.close(this.t('sf_enabled_ok'));
    });
  }

  protected startEmail(): void {
    void this.run(async () => {
      await firstValueFrom(this.api.sendSettingsCode('ENABLE'));
      this.sent.set(true);
      this.open('email');
    });
  }

  protected sendEnableCode(): void {
    void this.run(async () => {
      await firstValueFrom(this.api.sendSettingsCode('ENABLE'));
      this.sent.set(true);
    });
  }

  protected confirmEmail(): void {
    if (!this.codeValid()) {
      return;
    }
    void this.run(async () => {
      this.view.set(await firstValueFrom(this.api.enableEmailFactor(this.codeForm.controls.code.value)));
      this.close(this.t('sf_enabled_ok'));
    });
  }

  protected choose(method: SecondFactorMethod): void {
    void this.run(async () => {
      this.view.set(await firstValueFrom(this.api.setSecondFactorMethod(method)));
      this.message.set(this.t('sf_method_saved'));
    });
  }

  protected startDisable(v: SecondFactorView): void {
    this.disableMethod.set(v.method ?? v.methods[0]);
    this.open('disable');
  }

  protected sendDisableCode(): void {
    void this.run(async () => {
      await firstValueFrom(this.api.sendSettingsCode('DISABLE'));
      this.sent.set(true);
    });
  }

  protected disable(): void {
    const { password, code } = this.disableForm.getRawValue();
    void this.run(async () => {
      await firstValueFrom(this.api.disableSecondFactor(password, this.disableMethod(), code));
      this.view.set(await firstValueFrom(this.api.secondFactor()));
      this.close(this.t('sf_disabled_ok'));
    });
  }

  protected cancel(): void {
    this.close('');
  }

  private codeValid(): boolean {
    this.submitted.set(true);
    return this.codeForm.valid;
  }

  private open(mode: Mode): void {
    this.mode.set(mode);
    this.message.set('');
    this.submitted.set(false);
    this.codeForm.reset();
    this.disableForm.reset();
  }

  private close(message: string): void {
    this.mode.set('idle');
    this.setup.set(null);
    this.sent.set(false);
    this.message.set(message);
    this.codeForm.reset();
    this.disableForm.reset();
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await work();
    } catch (e) {
      const problem = problemOf(e);
      this.error.set(problem.code === 'TOKEN_EXPIRED' ? this.t('err_second_expired') : describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
