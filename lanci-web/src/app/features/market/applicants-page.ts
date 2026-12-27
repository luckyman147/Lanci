import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { Applicant, ApplicationStatus, Opportunity } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

/** P-03: the applicants of one opportunity. Opening this page is what marks them "seen" for the students. */
@Component({
  selector: 'app-applicants',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <a routerLink="/app/opportunities" class="small">← {{ t('ap_back') }}</a>
      <h1>{{ t('ap_title') }}</h1>
      @if (budgetText()) { <p class="muted">{{ t('ap_budget', { budget: budgetText() }) }}</p> }
      @if (items()?.length) {
        <div class="row sort">
          <label for="sort" class="small">{{ t('ap_sort') }}</label>
          <select id="sort" class="input" (change)="byOffer.set($any($event.target).value === 'offer')">
            <option value="date">{{ t('ap_sort_date') }}</option>
            <option value="offer">{{ t('ap_sort_offer') }}</option>
          </select>
        </div>
      }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (items(); as list) {
        @if (list.length === 0) { <div class="sheet"><p class="muted">{{ t('ap_empty') }}</p></div> }
        <ul class="list">
          @for (a of sorted(); track a.id) {
            <li class="sheet stack">
              <div class="row between">
                <div>
                  <h3>{{ a.studentName }} <span class="tag ok">{{ t('ap_verified') }}</span></h3>
                  <p class="small">{{ a.school }} · {{ a.fieldOfStudy }}</p>
                </div>
                <span class="tag" [class.ok]="a.status === 'SHORTLISTED' || a.status === 'ACCEPTED' || a.status === 'DELIVERED' || a.status === 'COMPLETED'" [class.bad]="a.status === 'DECLINED'">
                  {{ t(statusKey(a.status)) }}</span>
              </div>
              <p class="msg">{{ a.message }}</p>
              <p class="offer">
                @if (a.offerPrice !== undefined) { <strong>{{ t('ap_offer', { price: a.offerPrice }) }}</strong> }
                @else { <span class="muted">{{ t('ap_no_offer') }}</span> }
              </p>
              <div class="row">
                <a class="btn" [routerLink]="['/students', a.studentId, 'portfolio']">{{ t('ap_portfolio') }}</a>
                @if (a.hasCv) {
                  <button type="button" class="btn" (click)="downloadCv(a)" [disabled]="downloading() === a.id">{{ t('ap_cv') }}</button>
                } @else {
                  <span class="small muted">{{ t('ap_no_cv') }}</span>
                }
                @if (a.status === 'ACCEPTED' || a.status === 'DELIVERED' || a.status === 'COMPLETED') {
                  <a class="btn btn-primary" [routerLink]="['/app/chat', a.id]">{{ t('chat_open') }}</a>
                }
                @if (a.status === 'SENT' || a.status === 'SEEN') {
                  <button type="button" class="btn btn-primary" (click)="answer(a, 'SHORTLISTED')">{{ t('ap_shortlist') }}</button>
                }
                @if (a.status === 'SHORTLISTED') {
                  <button type="button" class="btn btn-primary" (click)="answer(a, 'ACCEPTED')">{{ t('ap_accept') }}</button>
                }
                @if (a.status === 'SENT' || a.status === 'SEEN' || a.status === 'SHORTLISTED') {
                  <button type="button" class="btn" (click)="answer(a, 'DECLINED')">{{ t('ap_decline') }}</button>
                }
              </div>
            </li>
          }
        </ul>
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 14px; }
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 14px; }
    .between { justify-content: space-between; align-items: flex-start; }
    .msg { white-space: pre-line; }
    .offer { margin: 0; }
    .sort { align-items: center; }
    .sort select { width: auto; }
  `,
})
export class ApplicantsPage implements OnInit {
  /** The route parameter, bound as an input. */
  readonly id = input.required<string>();

  private readonly api = inject(MarketApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<Applicant[] | null>(null);
  protected readonly error = signal('');
  protected readonly opportunity = signal<Opportunity | null>(null);
  protected readonly byOffer = signal(false);
  protected readonly downloading = signal('');

  /** Oldest first, or the lowest price first (candidates without a price come last). */
  protected readonly sorted = computed(() => {
    const list = [...(this.items() ?? [])];
    if (!this.byOffer()) return list;
    return list.sort((a, b) => (a.offerPrice ?? Infinity) - (b.offerPrice ?? Infinity));
  });

  protected readonly budgetText = computed(() => {
    const o = this.opportunity();
    const values = [o?.budgetMin, o?.budgetMax].filter((v): v is number => typeof v === 'number');
    if (!values.length) return '';
    const n = new Intl.NumberFormat(this.i18n.lang());
    return [...new Set(values)].map((v) => n.format(v)).join(' – ') + ' TND';
  });

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await firstValueFrom(this.api.applicants(this.id())));
      // the budget is only a comparison point: the list must show even if this call fails
      this.opportunity.set(await firstValueFrom(this.api.one(this.id())).catch(() => null));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  /** The CV is fetched with the business's own token, then handed to the browser as a download. */
  protected async downloadCv(a: Applicant): Promise<void> {
    this.error.set('');
    this.downloading.set(a.id);
    try {
      const blob = await firstValueFrom(this.api.candidateCv(a.id));
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = a.cvFileName ?? 'cv.pdf';
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 10_000);
    } catch {
      this.error.set(this.t('ap_cv_error'));
    } finally {
      this.downloading.set('');
    }
  }

  protected async answer(a: Applicant, status: ApplicationStatus): Promise<void> {
    this.error.set('');
    try {
      await firstValueFrom(this.api.answer(a.id, status));
      this.items.update((list) => list?.map((x) => (x.id === a.id ? { ...x, status } : x)) ?? null);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  protected statusKey(status: string): keyof Dictionary {
    return `app_${status}` as keyof Dictionary;
  }
}
