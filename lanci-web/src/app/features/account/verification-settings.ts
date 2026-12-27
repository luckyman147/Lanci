import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { CompanyVerificationState, VerificationState } from '../../core/api/models';
import { CompanyVerificationApi } from '../../core/api/company-verification-api';
import { VerificationApi } from '../../core/api/verification-api';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';

/** Settings, Verification: where the student verification stands, with a link to the full pages. */
@Component({
  selector: 'app-verification-settings',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="stack" aria-labelledby="sv-title">
      <h2 id="sv-title">{{ t('settings_verification') }}</h2>
      @if (company) {
        <p class="muted measure">{{ t('settings_ver_company_help') }}</p>
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        @if (companyState(); as c) {
          <div class="card stack" [attr.data-status]="c.status" id="sv-company-card">
            @switch (c.status) {
              @case ('PENDING') {
                <span class="tag wait">{{ t('ver_pending_tag') }}</span>
                <h3>{{ t('cv2_pending_title') }}</h3>
                <p class="muted">{{ t('cv2_pending_body') }}</p>
              }
              @case ('APPROVED') {
                <span class="tag ok">{{ t('cv2_ok_tag') }}</span>
                <h3>{{ t('cv2_ok_title') }}</h3>
                <p class="muted">{{ t('cv2_ok_body') }}</p>
                @if (c.validUntil) { <p class="small">{{ t('ver_valid_until', { date: day(c.validUntil) }) }}</p> }
              }
              @case ('REJECTED') {
                <span class="tag bad">{{ t('ver_rej_tag') }}</span>
                <h3>{{ t('cv2_rej_title') }}</h3>
                <p class="muted">{{ t('cv2_rej_fix') }}</p>
              }
              @default {
                <h3>{{ t('ver_ns_title') }}</h3>
                <p class="muted">{{ t('cv2_lead') }}</p>
              }
            }
            <div><a class="btn btn-primary" routerLink="/app/company/verification" id="sv-company-open">{{ t('settings_ver_company_open') }}</a></div>
          </div>
        }
      } @else if (!student) {
        <p class="muted measure" id="sv-students-only">{{ t('settings_ver_students_only') }}</p>
      } @else {
        <p class="muted measure">{{ t('settings_ver_help') }}</p>
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        @if (state(); as s) {
          <div class="card stack" [attr.data-status]="s.status" id="sv-card">
            @switch (s.status) {
              @case ('PENDING') {
                <span class="tag wait">{{ t('ver_pending_tag') }}</span>
                <h3>{{ t('ver_pending_title') }}</h3>
                <p class="muted">{{ t('ver_pending_body') }}</p>
              }
              @case ('APPROVED') {
                <span class="tag ok">{{ t('ver_ok_tag') }}</span>
                <h3>{{ t('ver_ok_title') }}</h3>
                <p class="muted">{{ t('ver_ok_body') }}</p>
                @if (s.validUntil) { <p class="small">{{ t('ver_valid_until', { date: day(s.validUntil) }) }}</p> }
              }
              @case ('REJECTED') {
                <span class="tag bad">{{ t('ver_rej_tag') }}</span>
                <h3>{{ t('ver_rej_title') }}</h3>
                <p class="muted">{{ t('ver_fix_now') }}</p>
              }
              @default {
                <h3>{{ t('ver_ns_title') }}</h3>
                <p class="muted">{{ t('ver_ns_body') }}</p>
              }
            }
            <div><a class="btn btn-primary" routerLink="/app/verification" id="sv-open">{{ t('settings_ver_open') }}</a></div>
          </div>
        }
      }
    </section>
  `,
  styles: `
    :host { display: block; padding: 28px; }
    .card { padding: 20px; border: 1px solid var(--rule); background: var(--sheet); }
  `,
})
export class VerificationSettings implements OnInit {
  private readonly api = inject(VerificationApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  /** Only student accounts have a verification. */
  private readonly auth = inject(AuthStore);
  protected readonly student = this.auth.can('verification:own:submit');
  /** A business verifies its company instead. */
  protected readonly company = this.auth.can('business:own:manage');
  private readonly companyApi = inject(CompanyVerificationApi);
  protected readonly companyState = signal<CompanyVerificationState | null>(null);

  protected readonly state = signal<VerificationState | null>(null);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    if (!this.student && !this.company) {
      return;
    }
    try {
      if (this.company) {
        this.companyState.set(await firstValueFrom(this.companyApi.status()));
        return;
      }
      this.state.set(await firstValueFrom(this.api.status()));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang(), { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
  }
}
