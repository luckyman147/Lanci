import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { AiStats, DayCount, IdentityStats, MarketStats } from '../core/models';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';
import { barHeights, words } from './parts';

const REFRESH_MS = 5 * 60_000;

/** BO-02: what is happening now, from identity, marketplace and the assistant. Each part loads on its own. */
@Component({
  selector: 'bo-dashboard',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">Overview</span><h1>Dashboard</h1></header>
    <div class="pg-body">
      @if (error()) { <div class="alert warn" role="status">{{ error() }}</div> }

      @if (identity(); as i) {
        <div class="pg-grid">
          <div class="sheet pg-stat"><span class="small">People</span><strong>{{ i.users }}</strong>
            <span class="small">{{ week(i.newUsersPerDay) }} new in 7 days</span></div>
          @if (session.can('verification:case:read')) {
            <a class="sheet pg-stat tile" routerLink="/admin/queue"><span class="small">Verifications waiting</span>
              <strong>{{ i.pendingVerifications }}</strong><span class="small">{{ i.escalatedVerifications }} escalated · {{ i.decidedToday }} decided today</span></a>
          } @else {
            <div class="sheet pg-stat"><span class="small">Verifications waiting</span><strong>{{ i.pendingVerifications }}</strong>
              <span class="small">{{ i.decidedToday }} decided today</span></div>
          }
          @if (market(); as m) {
            <div class="sheet pg-stat"><span class="small">Active opportunities</span><strong>{{ m.opportunitiesByStatus['ACTIVE'] ?? 0 }}</strong>
              <span class="small">{{ m.companies }} {{ m.companies === 1 ? 'company' : 'companies' }}</span></div>
            <div class="sheet pg-stat"><span class="small">Applications</span><strong>{{ total(m.applicationsByStatus) }}</strong>
              <span class="small">{{ m.jobsCompleted }} jobs completed</span></div>
            @if (session.can('opportunity:moderate')) {
              <a class="sheet pg-stat tile" routerLink="/admin/reports"><span class="small">Reported opportunities</span>
                <strong [style.color]="m.openReports > 0 ? 'var(--red)' : null">{{ m.openReports }}</strong><span class="small">waiting for a decision</span></a>
            } @else {
              <div class="sheet pg-stat"><span class="small">Reported opportunities</span><strong>{{ m.openReports }}</strong></div>
            }
            <div class="sheet pg-stat"><span class="small">Average rating</span><strong>{{ m.reviews ? m.averageRating : '–' }}</strong>
              <span class="small">{{ m.reviews }} reviews</span></div>
          }
          @if (ai(); as a) {
            <a class="sheet pg-stat tile" routerLink="/admin/ai-monitor"><span class="small">Assistant messages today</span>
              <strong>{{ a.today.messages }}</strong><span class="small">{{ a.today.activeUsers }} {{ a.today.activeUsers === 1 ? 'person' : 'people' }} · {{ a.today.usersAtLimit }} at the limit</span></a>
          }
        </div>

        <div class="pg-two">
          <section class="sheet stack" aria-labelledby="np"><h2 id="np">New people, last 14 days</h2>
            <div class="pg-bars" role="img" [attr.aria-label]="'New people per day'">
              @for (d of i.newUsersPerDay; track d.day; let k = $index) {
                <div class="col"><span class="num">{{ d.count }}</span><div class="bar" [style.height.px]="heights(i.newUsersPerDay)[k] * 0.8"></div>
                  <span class="day">{{ d.day.slice(8) }}</span></div>
              }
            </div></section>
          @if (market(); as m) {
            <section class="sheet stack" aria-labelledby="ap"><h2 id="ap">Applications, last 14 days</h2>
              <div class="pg-bars" role="img" [attr.aria-label]="'Applications per day'">
                @for (d of m.applicationsPerDay; track d.day; let k = $index) {
                  <div class="col"><span class="num">{{ d.count }}</span><div class="bar" style="background: var(--green)" [style.height.px]="heights(m.applicationsPerDay)[k] * 0.8"></div>
                    <span class="day">{{ d.day.slice(8) }}</span></div>
                }
              </div></section>
          }
        </div>

        <div class="pg-two">
          <section class="sheet stack"><h2>People by role</h2>
            <dl class="pg-dl">@for (r of entries(i.usersByRole); track r[0]) { <dt>{{ words(r[0]) }}</dt><dd>{{ r[1] }}</dd> }</dl></section>
          <section class="sheet stack"><h2>People by status</h2>
            <dl class="pg-dl">@for (r of entries(i.usersByStatus); track r[0]) { <dt>{{ words(r[0]) }}</dt><dd>{{ r[1] }}</dd> }</dl></section>
        </div>
      } @else if (!error()) {
        <div class="sheet"><span class="spinner" role="status"></span></div>
      }
    </div>
  `,
  styles: `
    .tile { color: inherit; }
    .tile:hover { border-color: var(--blue); }
  `,
})
export class Dashboard implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly session = inject(Session);
  protected readonly identity = signal<IdentityStats | null>(null);
  protected readonly market = signal<MarketStats | null>(null);
  protected readonly ai = signal<AiStats | null>(null);
  protected readonly error = signal('');
  protected readonly words = words;

  constructor() {
    const timer = setInterval(() => void this.load(), REFRESH_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected heights(series: DayCount[]): number[] {
    return barHeights(series.map((d) => d.count));
  }

  protected week(series: DayCount[]): number {
    return series.slice(-7).reduce((sum, d) => sum + d.count, 0);
  }

  protected total(counts: Record<string, number>): number {
    return Object.values(counts).reduce((a, b) => a + b, 0);
  }

  protected entries(counts: Record<string, number>): [string, number][] {
    return Object.entries(counts);
  }

  /** Each service answers on its own: one that is down leaves its cards out and says so. */
  private async load(): Promise<void> {
    const missing: string[] = [];
    const [identity, market, ai] = await Promise.all([
      firstValueFrom(this.api.identityStats()).catch((e) => { missing.push(messageOf(e)); return null; }),
      firstValueFrom(this.api.marketStats()).catch(() => { missing.push('the marketplace'); return null; }),
      this.session.can('audit:read') ? firstValueFrom(this.api.aiStats()).catch(() => { missing.push('the assistant'); return null; })
        : Promise.resolve(null),
    ]);
    if (identity) this.identity.set(identity);
    if (market) this.market.set(market);
    if (ai) this.ai.set(ai);
    this.error.set(missing.length && !identity ? missing[0] : missing.length ? 'Some numbers are not available right now: ' + missing.join(', ') + '.' : '');
  }
}
