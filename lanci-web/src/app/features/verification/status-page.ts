import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { VerificationStore } from './verification-store';

const POLL_MS = 30_000;

/** W06: where the verification stands. One card, shown for the student's own state. */
@Component({
  selector: 'app-verification-status',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <h1>{{ t('ver_status_title') }}</h1>
      <p class="muted lead">{{ t('ver_status_lead') }}</p>

      @if (store.state(); as s) {
        <section class="sheet stack" [attr.data-status]="s.status">
          @switch (s.status) {
            @case ('NOT_STARTED') {
              <h2>{{ t('ver_ns_title') }}</h2>
              <p class="muted">{{ t('ver_ns_body') }}</p>
              <div><a class="btn btn-primary" routerLink="/app/verification/details">{{ t('ver_start') }}</a></div>
            }
            @case ('DRAFT') {
              <h2>{{ t('ver_ns_title') }}</h2>
              <p class="muted">{{ t('ver_ns_body') }}</p>
              <div><a class="btn btn-primary" routerLink="/app/verification/details">{{ t('ver_resume') }}</a></div>
            }
            @case ('PENDING') {
              <span class="tag wait">{{ t('ver_pending_tag') }}</span>
              <h2>{{ t('ver_pending_title') }}</h2>
              <p class="muted">{{ t('ver_pending_body') }}</p>
              <ol class="timeline">
                <li class="done"><strong>{{ t('ver_tl_submitted') }}</strong><span class="small">{{ when(s.submittedAt) }}</span></li>
                <li class="now"><strong>{{ t('ver_tl_review') }}</strong>
                  <span class="small">{{ t('ver_tl_target', { date: target() }) }}</span></li>
                <li><strong>{{ t('ver_tl_decision') }}</strong></li>
              </ol>
            }
            @case ('APPROVED') {
              <span class="tag ok">{{ t('ver_ok_tag') }}</span>
              <h2>{{ t('ver_ok_title') }}</h2>
              <p class="muted">{{ t('ver_ok_body') }}</p>
              <div class="school">
                <strong>{{ s.details?.school }}</strong>
                <span class="small">{{ s.details?.fieldOfStudy }} · {{ s.details?.academicYear }}</span>
              </div>
              <div><a class="btn btn-primary" routerLink="/">{{ t('ver_browse') }}</a></div>
              <p class="small">{{ t('ver_valid_until', { date: day(s.validUntil) }) }}</p>
            }
            @case ('REJECTED') {
              <span class="tag bad">{{ t('ver_rej_tag') }}</span>
              <h2>{{ t('ver_rej_title') }}</h2>
              <div class="alert error">
                <strong>{{ t('ver_rej_reason', { reason: reason() }) }}</strong>
                @if (s.decision?.note) { <p>{{ s.decision?.note }}</p> }
              </div>
              <p class="muted">{{ t('ver_fix_now') }}</p>
              <div><button class="btn btn-primary" type="button" [disabled]="busy()" (click)="again()">{{ t('ver_fix') }}</button></div>
              <p class="small">{{ t('ver_attempt', { n: s.attempt, max: s.attemptsBeforeSeniorReview }) }}</p>
            }
            @case ('EXPIRED') {
              <span class="tag bad">{{ t('ver_exp_tag') }}</span>
              <h2>{{ t('ver_exp_title') }}</h2>
              <p class="muted">{{ t('ver_exp_body') }}</p>
              <div><button class="btn btn-primary" type="button" [disabled]="busy()" (click)="again()">{{ t('ver_again') }}</button></div>
            }
          }
          @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        </section>
      } @else if (failed()) {
        <div class="alert error" role="alert">{{ failed() }}</div>
      } @else {
        <div class="center"><span class="spinner" role="status"></span></div>
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 640px; }
    .lead { margin: 8px 0 24px; }
    .tag { justify-self: start; font-size: 12.5px; font-weight: 600; border-radius: var(--r-field); padding: 4px 10px; }
    .tag.wait { background: #fdf0d6; color: #7a5208; }
    .tag.ok { background: #e3f6ec; color: #0e6a43; }
    .tag.bad { background: #fde6e7; color: #8b2024; }
    .school { border: 1px solid #bfe3d1; background: #f4fbf7; border-radius: var(--r-field); padding: 14px 16px; display: grid; }
    .timeline { list-style: none; margin: 4px 0 0; padding: 0; display: grid; gap: 14px; }
    .timeline li { display: grid; padding-inline-start: 22px; position: relative; color: var(--muted); }
    .timeline li::before { content: ''; position: absolute; inset-inline-start: 0; top: 5px; width: 10px; height: 10px;
      border-radius: 50%; background: #cdd3e6; }
    .timeline li.done::before { background: var(--green); }
    .timeline li.now::before { background: var(--amber); }
    .timeline li.done, .timeline li.now { color: var(--ink); }
  `,
})
export class VerificationStatusPage implements OnInit {
  protected readonly store = inject(VerificationStore);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly failed = signal('');

  protected readonly reason = computed(() => {
    const code = this.store.state()?.decision?.reasonCode;
    const key = `reason_${code}`;
    return code && this.i18n.has(key) ? this.t(key) : this.t('reason_OTHER');
  });
  protected readonly target = computed(() => this.when(this.addWorkingDays(this.store.state()?.submittedAt, 2)));

  constructor() {
    // the status changes on this page: look again while a reviewer may be deciding
    const timer = setInterval(() => {
      if (this.store.status() === 'PENDING') void this.refresh();
    }, POLL_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  async ngOnInit(): Promise<void> {
    await this.refresh();
  }

  protected async again(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await this.store.restart();
      await this.router.navigateByUrl('/app/verification/details');
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }

  private async refresh(): Promise<void> {
    try {
      await this.store.load();
      this.failed.set('');
    } catch (e) {
      if (!this.store.state()) this.failed.set(describe(e, this.i18n).message);
    }
  }

  private locale(): string {
    return this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang();
  }

  protected when(iso?: string | Date): string {
    if (!iso) return '';
    return new Intl.DateTimeFormat(this.locale(), { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
      .format(new Date(iso));
  }

  protected day(iso?: string): string {
    return iso ? new Intl.DateTimeFormat(this.locale(), { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso)) : '';
  }

  /** Saturday and Sunday do not count towards the two-day target. */
  private addWorkingDays(iso: string | undefined, days: number): Date | undefined {
    if (!iso) return undefined;
    const date = new Date(iso);
    for (let left = days; left > 0; ) {
      date.setDate(date.getDate() + 1);
      if (date.getDay() !== 0 && date.getDay() !== 6) left--;
    }
    return date;
  }
}
