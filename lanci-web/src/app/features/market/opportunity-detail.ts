import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { JobApi } from '../../core/api/job-api';
import { CvInfo, Opportunity, Reviews } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';
import { AiFillButton } from '../../shared/ai-fill-button';
import { MODE_LABEL, OppType, TYPE_LABEL } from '../home/sample-opportunities';
import { ReviewsSection } from '../reviews/reviews-section';
import { ReportPanel } from './report-panel';
import { VerificationStore } from '../verification/verification-store';

/** O-06 and P-01: the whole opportunity, and the form to apply for a verified student. */
@Component({
  selector: 'app-opportunity-detail',
  imports: [ReactiveFormsModule, RouterLink, ReviewsSection, ReportPanel, AiFillButton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <a routerLink="/opportunities" class="small">← {{ t('opp_back') }}</a>
      @if (o(); as o) {
        <article class="stack head">
          <div class="row">
            <span class="tag">{{ t(typeLabel[lower(o.type)]) }}</span>
            <span class="tag">{{ t(modeLabel[lower(o.mode)]) }}</span>
            <span class="small">{{ t('opp_ends', { date: day(o.deadline) }) }}</span>
          </div>
          <h1>{{ o.title }}</h1>
          <p class="muted"><strong>{{ o.companyName }}</strong> · {{ o.companySector }} · {{ o.city }}
            @if (o.companyVerified) { <span class="verified" id="detail-verified">✓ {{ t('opp_verified_company') }}</span> }</p>
          @if (reviews(); as r) {
            @if (r.count > 0) {
              <p class="rating" [attr.aria-label]="t('rev_company_rating', { avg: r.average, n: r.count })">
                <span class="stars" aria-hidden="true">★</span> <strong>{{ r.average }}</strong>
                <span class="muted"> · {{ t(r.count === 1 ? 'rev_count_one' : 'rev_count', { n: r.count }) }}</span></p>
            } @else {
              <p class="small muted">{{ t('rev_company_none') }}</p>
            }
          }
        </article>

        <section class="sheet stack">
          <h2>{{ t('opp_about') }}</h2>
          <p class="body">{{ o.description }}</p>
          <p><strong>{{ t('opp_budget') }}:</strong> {{ budget(o) }}</p>
        </section>

        <section class="sheet stack apply" aria-live="polite">
          @if (!isStudent()) {
            <p class="muted">{{ t('opp_business_view') }}</p>
          } @else if (o.myApplication) {
            <h2>{{ t('opp_applied') }}</h2>
            <p>{{ t('opp_applied_status', { status: t(statusKey(o.myApplication)) }) }}</p>
            <div><a class="btn" routerLink="/app/applications">{{ t('apps_title') }}</a></div>
          } @else if (!verified()) {
            <h2>{{ t('opp_apply_title') }}</h2>
            <p class="muted">{{ t('opp_verify_first') }}</p>
            <div><a class="btn btn-primary" routerLink="/app/verification">{{ t('ver_start') }}</a></div>
          } @else {
            <h2>{{ t('opp_apply_title') }}</h2>
            <p class="muted">{{ t('opp_apply_lead') }}</p>
            <form class="stack" [formGroup]="form" (ngSubmit)="apply()" novalidate>
              <div class="field">
                <label for="message">{{ t('opp_message') }}</label>
                <textarea id="message" class="input" rows="6" formControlName="message" maxlength="1000"
                          [class.invalid]="!!problem()"></textarea>
                <span class="hint">{{ t('opp_message_hint') }}</span>
                <app-ai-fill-button form="APPLICATION_MESSAGE" [facts]="applyFacts" [opportunityId]="id()"
                                    (drafted)="form.controls.message.setValue($event)" />
              </div>
              <div class="field">
                <label for="offer">{{ t('opp_offer') }}</label>
                <input id="offer" class="input" type="number" inputmode="numeric" min="0" max="1000000" step="1"
                       formControlName="offer" />
                <span class="hint">{{ t('opp_offer_hint') }}</span>
              </div>
              @if (cv(); as info) {
                @if (info.present) {
                  <label class="checkbox">
                    <input type="checkbox" formControlName="attachCv" />
                    {{ t('opp_attach_cv', { name: info.fileName ?? '' }) }}
                  </label>
                } @else {
                  <p class="small muted">{{ t('opp_no_cv') }} <a routerLink="/app/portfolio">{{ t('opp_add_cv') }}</a></p>
                }
              }
              @if (problem()) { <div class="alert error" role="alert">{{ problem() }}</div> }
              <div class="row">
                <button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('opp_send') }}</button>
                <a class="btn" routerLink="/app/assistant" [queryParams]="{ opportunity: o.id }">{{ t('ai_ask_link') }}</a>
              </div>
            </form>
          }
        </section>
        <app-reviews-section [reviews]="reviews()" />
        @if (canReport()) { <app-report-panel [opportunityId]="o.id" /> }
      } @else if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      } @else {
        <div class="center"><span class="spinner" role="status"></span></div>
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 18px; }
    .head h1 { font-size: 34px; }
    .verified { color: #0e6a43; font-weight: 600; font-size: 13px; margin-inline-start: 8px; }
    .body { white-space: pre-line; line-height: 1.6; }
    .rating { margin: 0; }
    .stars { letter-spacing: 2px; color: #f2a93b; }
    textarea { resize: vertical; }
  `,
})
export class OpportunityDetail implements OnInit {
  /** The route parameter, bound as an input. */
  readonly id = input.required<string>();

  private readonly api = inject(MarketApi);
  private readonly portfolio = inject(PortfolioApi);
  private readonly jobs = inject(JobApi);
  private readonly verification = inject(VerificationStore);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  private readonly store = inject(AuthStore);
  private readonly user = this.store.user;
  protected readonly t = this.i18n.t;
  protected readonly typeLabel: Record<string, keyof Dictionary> = TYPE_LABEL;
  protected readonly modeLabel = MODE_LABEL as Record<string, keyof Dictionary>;

  protected readonly o = signal<Opportunity | null>(null);
  protected readonly error = signal('');
  protected readonly problem = signal('');
  protected readonly busy = signal(false);
  protected readonly applyFacts = (): Record<string, string> => {
    const v = this.form.getRawValue();
    return { notes: v.message, offerPrice: v.offer === null ? '' : String(v.offer) };
  };

  protected readonly form = new FormGroup({
    message: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    offer: new FormControl<number | null>(null, [Validators.min(0), Validators.max(1000000)]),
    attachCv: new FormControl(true, { nonNullable: true }),
  });
  protected readonly cv = signal<CvInfo | null>(null);
  protected readonly reviews = signal<Reviews | null>(null);
  protected readonly canReport = computed(() => this.store.can('report:own:create'));
  protected readonly isStudent = computed(() => this.user()?.roles.includes('STUDENT') ?? false);
  protected readonly verified = computed(() => this.verification.status() === 'APPROVED');

  async ngOnInit(): Promise<void> {
    try {
      this.o.set(await firstValueFrom(this.api.detail(this.id())));
      // the rating is a complement: the opportunity shows even if it cannot be loaded
      const companyId = this.o()?.companyId;
      if (companyId) {
        this.reviews.set(await firstValueFrom(this.jobs.companyReviews(companyId)).catch(() => null));
      }
      if (this.isStudent()) {
        await this.verification.load();
        // only the apply form needs it; a failure to read it must not hide the form
        if (this.verified() && !this.o()?.myApplication) {
          this.cv.set(await firstValueFrom(this.portfolio.cv()).catch(() => null));
        }
      }
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  protected async apply(): Promise<void> {
    this.busy.set(true);
    this.problem.set('');
    try {
      const { message, offer, attachCv } = this.form.getRawValue();
      await firstValueFrom(this.api.apply(this.id(), message, offer, attachCv));
      await this.router.navigateByUrl('/app/applications');
    } catch (e) {
      this.problem.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }

  protected lower(value: string): OppType {
    return value.toLowerCase() as OppType;
  }

  protected statusKey(status: string): keyof Dictionary {
    return `app_${status}` as keyof Dictionary;
  }

  private locale(): string {
    return this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang();
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.locale(), { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
  }

  protected budget(o: Opportunity): string {
    const n = new Intl.NumberFormat(this.locale());
    const values = [o.budgetMin, o.budgetMax].filter((v): v is number => typeof v === 'number');
    return values.length ? [...new Set(values)].map((v) => n.format(v)).join(' – ') + ' TND' : this.t('opp_budget_none');
  }
}
