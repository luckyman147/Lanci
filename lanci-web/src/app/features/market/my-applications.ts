import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { MyApplication } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

/** P-02: the student's applications and the business's answers. */
@Component({
  selector: 'app-my-applications',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <h1>{{ t('apps_title') }}</h1>
      <p class="muted">{{ t('apps_lead') }}</p>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (items(); as list) {
        @if (list.length === 0) {
          <div class="sheet stack">
            <p class="muted">{{ t('apps_empty') }}</p>
            <div><a class="btn btn-primary" routerLink="/opportunities">{{ t('apps_browse') }}</a></div>
          </div>
        }
        <ul class="list">
          @for (a of list; track a.id) {
            <li class="sheet stack">
              <div class="row between">
                <h3><a [routerLink]="['/opportunities', a.opportunityId]">{{ a.opportunityTitle }}</a></h3>
                <span class="tag" [class.ok]="a.status === 'ACCEPTED' || a.status === 'SHORTLISTED' || a.status === 'DELIVERED' || a.status === 'COMPLETED'"
                      [class.bad]="a.status === 'DECLINED'" [class.wait]="a.status === 'SENT' || a.status === 'SEEN'">
                  {{ t(statusKey(a.status)) }}</span>
              </div>
              <p class="small">{{ a.companyName }} · {{ t('apps_sent_on', { date: day(a.createdAt) }) }}</p>
              <p class="msg">{{ a.message }}</p>
              @if (a.offerPrice !== undefined || a.hasCv) {
                <p class="small muted">
                  @if (a.offerPrice !== undefined) { {{ t('apps_offer', { price: a.offerPrice }) }} }
                  @if (a.offerPrice !== undefined && a.hasCv) { · }
                  @if (a.hasCv) { {{ t('apps_cv_attached') }} }
                </p>
              }
              @if (a.status === 'ACCEPTED' || a.status === 'DELIVERED' || a.status === 'COMPLETED') {
                <div><a class="btn btn-primary" [routerLink]="['/app/chat', a.id]">{{ t('chat_open') }}</a></div>
              }
            </li>
          }
        </ul>
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 14px; }
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 14px; }
    .between { justify-content: space-between; }
    .msg { color: var(--muted); white-space: pre-line; }
  `,
})
export class MyApplications implements OnInit {
  private readonly api = inject(MarketApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<MyApplication[] | null>(null);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await firstValueFrom(this.api.myApplications()));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  protected statusKey(status: string): keyof Dictionary {
    return `app_${status}` as keyof Dictionary;
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang(),
      { day: 'numeric', month: 'long' }).format(new Date(iso));
  }
}
