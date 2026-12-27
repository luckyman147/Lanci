import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { Opportunity } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

/** O-02: a business's own opportunities, with the actions that change them. */
@Component({
  selector: 'app-my-opportunities',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="row top">
        <h1>{{ t('mo_title') }}</h1>
        <a class="btn btn-primary" routerLink="/app/opportunities/new">{{ t('mo_new') }}</a>
      </div>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (unverified()) {
        <div class="alert warn" id="mo-unverified">{{ t('mo_unverified') }} <a routerLink="/app/company/verification">{{ t('mo_verify_link') }}</a></div>
      }
      @if (noCompany()) {
        <div class="sheet stack"><p class="muted">{{ t('mo_need_company') }}</p>
          <div><a class="btn btn-primary" routerLink="/app/company">{{ t('co_title') }}</a></div></div>
      } @else if (items(); as list) {
        @if (list.length === 0) { <div class="sheet"><p class="muted">{{ t('mo_empty') }}</p></div> }
        <ul class="list">
          @for (o of list; track o.id) {
            <li class="sheet row between">
              <div class="stack info">
                <h3>{{ o.title }}</h3>
                <p class="small">{{ o.city }} · {{ t('opp_ends', { date: day(o.deadline) }) }} ·
                  {{ t('mo_applicants', { n: o.applicants ?? 0 }) }}</p>
                <span class="tag" [class.ok]="o.status === 'ACTIVE'" [class.wait]="o.status === 'PAUSED'">{{ t(statusKey(o.status)) }}</span>
                @if (o.moderation === 'HIDDEN' || o.moderation === 'REMOVED') {
                  <span class="tag bad" [attr.title]="t('mo_moderated_hint')">{{ t(o.moderation === 'HIDDEN' ? 'mo_hidden' : 'mo_removed') }}</span>
                }
              </div>
              <div class="row actions">
                <a class="btn" [routerLink]="['/app/opportunities', o.id, 'applicants']">{{ t('mo_view_applicants') }}</a>
                @if (o.status !== 'CLOSED') {
                  <a class="btn" [routerLink]="['/app/opportunities', o.id, 'edit']">{{ t('mo_edit') }}</a>
                  @if (o.status === 'ACTIVE') { <button type="button" class="btn" (click)="change(o, 'pause')">{{ t('mo_pause') }}</button> }
                  @else { <button type="button" class="btn" (click)="change(o, 'resume')">{{ t('mo_resume') }}</button> }
                  <button type="button" class="btn" (click)="change(o, 'close')">{{ t('mo_close') }}</button>
                }
                <button type="button" class="btn" (click)="remove(o)">{{ t('mo_delete') }}</button>
              </div>
            </li>
          }
        </ul>
      }
    </main>
  `,
  styles: `
    .top { justify-content: space-between; margin-bottom: 18px; }
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 12px; }
    .between { justify-content: space-between; align-items: flex-start; }
    .info { gap: 6px; }
    .actions .btn { padding: 8px 14px; font-size: 13px; }
  `,
})
export class MyOpportunities implements OnInit {
  private readonly api = inject(MarketApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<Opportunity[] | null>(null);
  protected readonly error = signal('');
  protected readonly noCompany = signal(false);
  /** True when the company page exists and is not verified (or its verification ran out). */
  protected readonly unverified = signal(false);

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await firstValueFrom(this.api.mine()));
    } catch (e) {
      if (problemOf(e).code === 'COMPANY_REQUIRED') this.noCompany.set(true);
      else this.error.set(describe(e, this.i18n).message);
    }
    try {
      this.unverified.set(!(await firstValueFrom(this.api.company())).verified);
    } catch {
      // no company page yet, or a passing problem: the banner is only a hint
    }
  }

  protected async change(o: Opportunity, action: 'pause' | 'resume' | 'close'): Promise<void> {
    await this.run(async () => {
      const updated = await firstValueFrom(this.api.change(o.id, action));
      this.items.update((list) => list?.map((x) => (x.id === o.id ? updated : x)) ?? null);
    });
  }

  protected async remove(o: Opportunity): Promise<void> {
    if (!confirm(this.t('mo_confirm_delete'))) return;
    await this.run(async () => {
      await firstValueFrom(this.api.remove(o.id));
      this.items.update((list) => list?.filter((x) => x.id !== o.id) ?? null);
    });
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.error.set('');
    try {
      await work();
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  protected statusKey(status: string): keyof Dictionary {
    return `status_${status}` as keyof Dictionary;
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang(),
      { day: 'numeric', month: 'short' }).format(new Date(iso));
  }
}
