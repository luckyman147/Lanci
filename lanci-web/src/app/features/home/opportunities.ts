import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { MarketMode, MarketType, Opportunity } from '../../core/api/models';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';
import {
  MODE_LABEL, OppType, SAMPLE_OPPORTUNITIES, TYPE_LABEL,
} from './sample-opportunities';

const TYPES = Object.keys(TYPE_LABEL).map((k) => k.toUpperCase()) as MarketType[];
const MODES: MarketMode[] = ['REMOTE', 'ONSITE', 'HYBRID'];

/**
 * The board: real opportunities from marketplace-service, with search and filters. When the marketplace has
 * none yet, the landing page falls back to labelled examples so a first visitor never sees an empty page.
 */
@Component({
  selector: 'app-opportunities',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="page board" aria-labelledby="opp-title">
      <header class="top">
        <h2 id="opp-title">{{ t('opp_title') }}</h2>
        <p class="count" id="opp-count">{{ t('opp_count', { n: total() }) }}</p>
      </header>
      @if (samples()) { <p class="small measure">{{ t('opp_sample_note') }}</p> }

      <div class="kinds" role="radiogroup" [attr.aria-label]="t('opp_all_types')">
        <button type="button" role="radio" class="kind-btn" id="kind-all" [attr.aria-checked]="!kind()" (click)="pick('', kind)">{{ t('opp_all_types') }}</button>
        @for (k of types; track k) {
          <button type="button" role="radio" class="kind-btn" [id]="'kind-' + k" [attr.aria-checked]="kind() === k"
                  (click)="pick(k, kind)">{{ t(typeLabel[lower(k)]) }}</button>
        }
      </div>

      <form class="bar" role="search" (submit)="$event.preventDefault()">
        <label class="sr-only" for="q">{{ t('opp_search') }}</label>
        <input id="q" type="search" class="ctl grow" [placeholder]="t('opp_search')" [value]="query()"
               (input)="type($any($event.target).value, query)" />
        <label class="sr-only" for="city">{{ t('opp_city') }}</label>
        <input id="city" type="search" class="ctl" [placeholder]="t('opp_city')" [value]="city()"
               (input)="type($any($event.target).value, city)" />
        <label class="sr-only" for="mode">{{ t('opp_all_modes') }}</label>
        <select id="mode" class="ctl" [value]="mode()" (change)="pick($any($event.target).value, mode)">
          <option value="" [selected]="!mode()">{{ t('opp_all_modes') }}</option>
          @for (m of modes; track m) { <option [value]="m" [selected]="mode() === m">{{ t(modeLabel[lower(m)]) }}</option> }
        </select>
      </form>

      @if (!loading() && shown().length === 0) { <p class="empty" role="status">{{ t('opp_empty') }}</p> }
      <ul class="grid">
        @if (loading() && shown().length === 0) {
          @for (n of placeholders; track n) { <li class="sk" aria-hidden="true"></li> }
        }
        @for (o of shown(); track o.id) {
          <li class="card">
            <p class="meta">
              <span class="kind">{{ t(typeLabel[lower(o.type)]) }}</span>
              <span>{{ t(modeLabel[lower(o.mode)]) }}</span>
            </p>
            <h3>
              @if (samples()) {
                <a routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ o.title }}</a>
              } @else {
                <a [routerLink]="['/opportunities', o.id]">{{ o.title }}</a>
              }
            </h3>
            <p class="company">{{ o.companyName }} · {{ o.city }}
              @if (o.companyVerified) { <span class="verified" [attr.title]="t('opp_verified_company')">✓ {{ t('opp_verified_company') }}</span> }</p>
            <p class="foot">
              <strong class="price">{{ price(o) }}</strong>
              <span class="when" [class.urgent]="urgent(o)">{{ deadlineText(o) }}</span>
            </p>
          </li>
        }
      </ul>
      @if (hasMore()) {
        <div class="center"><button type="button" class="btn" [disabled]="loading()" (click)="more()">{{ t('opp_more') }}</button></div>
      }
    </section>
  `,
  styles: `
    .board { padding-block: 40px 24px; display: grid; gap: 20px; }
    .top { display: flex; align-items: baseline; gap: 16px; flex-wrap: wrap; }
    .count { color: var(--muted); font-size: 14px; }
    .kinds { display: flex; flex-wrap: wrap; gap: 4px 20px; border-bottom: 1px solid var(--rule); }
    .kind-btn { border: 0; background: none; font: inherit; font-weight: 500; color: var(--muted); padding: 8px 0 10px; cursor: pointer;
      border-bottom: 2px solid transparent; margin-bottom: -1px; }
    .kind-btn:hover { color: var(--ink); }
    .kind-btn[aria-checked='true'] { color: var(--ink); border-bottom-color: var(--ink); }
    .kind-btn:focus-visible { outline: 3px solid #9db8ff; outline-offset: 2px; }
    .bar { display: flex; gap: 10px; flex-wrap: wrap; }
    .ctl { background: #fff; color: var(--ink); border: 1px solid #c9cfe2; border-radius: var(--r-field); padding: 10px 14px; font: inherit; min-width: 150px; }
    .ctl::placeholder { color: #6f7898; }
    .ctl:hover { border-color: #aeb7d3; }
    .ctl:focus-visible { outline: 3px solid #9db8ff; outline-offset: 2px; }
    .grow { flex: 1 1 240px; }
    .grid { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; }
    .card { position: relative; display: grid; gap: 6px; align-content: start; padding: 20px 22px; background: #fff; border: 1px solid var(--ink); border-radius: var(--r-sheet); }
    .card:hover h3 a { color: var(--blue); }
    .meta { display: flex; gap: 10px; font-size: 12.5px; color: var(--muted); }
    .kind { color: var(--ink); font-weight: 600; }
    h3 { font-size: 20px; font-weight: 500; line-height: 1.3; }
    h3 a { color: var(--ink); }
    h3 a::after { content: ''; position: absolute; inset: 0; } /* the whole card is the link */
    h3 a:hover { text-decoration: none; }
    .company { color: var(--muted); font-size: 14px; }
    .verified { color: #0e6a43; font-weight: 600; font-size: 12.5px; margin-inline-start: 8px; white-space: nowrap; }
    .foot { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; margin-top: 10px; font-variant-numeric: tabular-nums; }
    .when { font-size: 13px; color: var(--muted); }
    .when.urgent { color: var(--red); font-weight: 600; }
    .sk { height: 130px; border: 1px solid var(--rule); border-radius: var(--r-sheet); background: linear-gradient(var(--rule), var(--rule)) 0 28px / 40% 10px no-repeat,
      linear-gradient(var(--rule), var(--rule)) 0 56px / 75% 16px no-repeat, linear-gradient(var(--rule), var(--rule)) 0 92px / 30% 10px no-repeat; opacity: 0.6; }
    .empty { padding: 32px 0; color: var(--muted); }
    @media (max-width: 760px) {
      .grid { grid-template-columns: 1fr; }
      .ctl { flex: 1 1 100%; }
    }
  `,
})
export class Opportunities implements OnInit {
  /** How many cards to ask for at a time. */
  readonly pageSize = input(12);

  protected readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly api = inject(MarketApi);

  protected readonly typeLabel: Record<string, keyof Dictionary> = TYPE_LABEL;
  protected readonly modeLabel = MODE_LABEL as Record<string, keyof Dictionary>;
  protected readonly types = TYPES;
  protected readonly placeholders = [1, 2, 3, 4, 5, 6];
  protected readonly modes = MODES;

  protected readonly query = signal('');
  protected readonly city = signal('');
  protected readonly kind = signal<MarketType | ''>('');
  protected readonly mode = signal<MarketMode | ''>('');
  protected readonly items = signal<Opportunity[]>([]);
  protected readonly total = signal(0);
  protected readonly loading = signal(true);
  /** True when the marketplace has nothing yet and nothing is being searched: labelled examples are shown. */
  /** Start with this kind selected (the category tiles on the home page link here with ?type=LOGO). */
  readonly initialType = input<string>('');
  protected readonly samples = signal(false);
  private page = 0;
  private typing: ReturnType<typeof setTimeout> | undefined;

  protected readonly shown = computed<Opportunity[]>(() => this.samples() ? this.sampleCards() : this.items());
  protected readonly hasMore = computed(() => !this.samples() && this.items().length < this.total());

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.typing));
  }

  ngOnInit(): Promise<void> {
    const start = this.initialType();
    if (start && TYPES.includes(start as MarketType)) this.kind.set(start as MarketType);
    return this.load(true);
  }

  protected lower(value: string): OppType {
    return value.toLowerCase() as OppType;
  }

  /** Text filters wait for a pause in typing before asking the server. */
  protected type(value: string, target: { set(v: string): void }): void {
    target.set(value);
    clearTimeout(this.typing);
    this.typing = setTimeout(() => void this.load(true), 300);
  }

  protected pick<T>(value: T, target: { set(v: T): void }): void {
    target.set(value);
    void this.load(true);
  }

  protected more(): Promise<void> {
    return this.load(false);
  }

  private async load(reset: boolean): Promise<void> {
    this.loading.set(true);
    this.page = reset ? 0 : this.page + 1;
    try {
      const filter = { q: this.query(), city: this.city(), type: this.kind(), mode: this.mode() };
      const result = await firstValueFrom(this.api.list(filter, this.page, this.pageSize()));
      this.items.update((current) => (reset ? result.items : [...current, ...result.items]));
      this.total.set(result.total);
      this.samples.set(result.total === 0 && !this.filtered());
    } catch {
      this.items.set([]);
      this.samples.set(!this.filtered());
    } finally {
      this.loading.set(false);
    }
  }

  private filtered(): boolean {
    return !!(this.query().trim() || this.city().trim() || this.kind() || this.mode());
  }

  /** The labelled examples, shaped like real cards so one template draws both. */
  private sampleCards(): Opportunity[] {
    const q = this.query().trim().toLowerCase();
    return SAMPLE_OPPORTUNITIES.map((s) => ({
      id: String(s.id), title: s.title[this.i18n.lang()], description: '', type: s.type.toUpperCase() as MarketType,
      mode: s.mode.toUpperCase() as MarketMode, city: s.city, budgetMin: s.budget[0], budgetMax: s.budget[1],
      deadline: new Date(Date.now() + s.deadlineInDays * 86_400_000).toISOString(), status: 'ACTIVE' as const,
      companyName: s.company, companySector: '', createdAt: '',
    })).filter((o) => !q || o.companyName.toLowerCase().includes(q) || o.title.toLowerCase().includes(q));
  }

  private locale(): string {
    return this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang();
  }

  /** Whole days until the deadline, counted from the start of today (0 = the last day). */
  private daysLeft(o: Opportunity): number {
    const end = new Date(o.deadline);
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    end.setHours(0, 0, 0, 0);
    return Math.round((end.getTime() - start.getTime()) / 86_400_000);
  }

  protected urgent(o: Opportunity): boolean {
    return this.daysLeft(o) <= 3;
  }

  /** "Closing today", "3 days left" while it is close, the date otherwise. */
  protected deadlineText(o: Opportunity): string {
    const days = this.daysLeft(o);
    if (days <= 0) return this.t('opp_closing');
    return days <= 7 ? this.t('opp_days_left', { n: days }) : this.t('opp_deadline', { date: this.day(o.deadline) });
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.locale(), { day: 'numeric', month: 'short' }).format(new Date(iso));
  }

  protected price(o: Opportunity): string {
    const n = new Intl.NumberFormat(this.locale());
    const values = [o.budgetMin, o.budgetMax].filter((v): v is number => v !== undefined && v !== null);
    if (values.length === 0) return this.t('opp_budget_none');
    return [...new Set(values)].map((v) => n.format(v)).join(' – ') + ' TND';
  }
}
