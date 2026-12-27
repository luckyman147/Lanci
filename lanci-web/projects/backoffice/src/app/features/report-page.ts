import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { ReportAction, ReportDetail } from '../core/models';
import { messageOf } from '../core/problem';
import { ReasonForm, dateTime, stateClass, words } from './parts';

interface Choice {
  action: ReportAction;
  label: string;
  danger: boolean;
  tells: string;
}

/** BO-04: the reported opportunity, what people said, and the decision with its reason. */
@Component({
  selector: 'bo-report-page',
  imports: [RouterLink, ReasonForm],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><a routerLink="/admin/reports" class="small">← Reports</a><h1>{{ detail()?.title ?? 'Reported opportunity' }}</h1></header>
    <div class="pg-body">
      @if (done()) { <div class="alert ok" role="status">{{ done() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (detail(); as d) {
        <div class="pg-two">
          <section class="sheet stack"><h2>The opportunity</h2>
            <dl class="pg-dl">
              <dt>Business</dt><dd>{{ d.companyName }} ({{ d.companySector }})</dd>
              <dt>Type</dt><dd>{{ words(d.type) }} · {{ words(d.mode) }} · {{ d.city }}</dd>
              <dt>Budget</dt><dd>{{ budget(d) }}</dd>
              <dt>Public state</dt><dd><span class="tag" [class]="'tag ' + state(d.moderation)">{{ words(d.moderation) }}</span>
                @if (d.moderationReason) { <span class="small"> {{ d.moderationReason }}</span> }</dd>
            </dl>
            <p class="body">{{ d.description }}</p>
          </section>

          <section class="sheet stack"><h2>What people said</h2>
            @for (r of d.reports; track $index) {
              <p><span class="tag">{{ words(r.reason) }}</span> <span class="tag" [class]="r.status === 'OPEN' ? 'tag wait' : 'tag'">{{ words(r.status) }}</span>
                <span class="small"> {{ time(r.createdAt) }}</span>
                @if (r.details) { <br />{{ r.details }} }</p>
            } @empty { <p class="muted">No reports.</p> }
            <p class="small">People who report stay anonymous to the business and to staff.</p>
          </section>
        </div>

        <section class="sheet stack"><h2>Decision</h2>
          @if (!choice()) {
            <div class="row">
              @for (c of choices(d); track c.action) {
                <button type="button" class="btn" [class.btn-danger]="c.danger" (click)="choice.set(c)">{{ c.label }}</button>
              }
            </div>
          } @else {
            <bo-reason-form [label]="'Why: ' + choice()!.label.toLowerCase() + '?'" [action]="choice()!.label" [danger]="choice()!.danger"
                            [busy]="busy()" [tells]="choice()!.tells" (confirmed)="decide(d, $event)" (cancelled)="choice.set(null)" />
          }
        </section>
      } @else if (!error()) {
        <div class="sheet"><span class="spinner" role="status"></span></div>
      }
    </div>
  `,
  styles: `.body { white-space: pre-line; }`,
})
export class ReportPage implements OnInit {
  readonly id = input.required<string>();

  private readonly api = inject(AdminApi);
  protected readonly detail = signal<ReportDetail | null>(null);
  protected readonly choice = signal<Choice | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly done = signal('');
  protected readonly words = words;
  protected readonly time = dateTime;
  protected readonly state = stateClass;

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected budget(d: ReportDetail): string {
    const values = [d.budgetMin, d.budgetMax].filter((v): v is number => typeof v === 'number');
    return values.length ? [...new Set(values)].join(' – ') + ' TND' : 'Not given';
  }

  /** What staff may do from the current state. */
  protected choices(d: ReportDetail): Choice[] {
    const open = d.reports.some((r) => r.status === 'OPEN');
    const out: Choice[] = [];
    if (d.moderation === 'VISIBLE') {
      if (open) out.push({ action: 'dismiss', label: 'Dismiss the reports', danger: false, tells: 'kept as the decision' });
      out.push({ action: 'hide', label: 'Hide the opportunity', danger: true, tells: 'sent to the business' });
    }
    if (d.moderation !== 'REMOVED') out.push({ action: 'remove', label: 'Remove the opportunity', danger: true, tells: 'sent to the business' });
    if (d.moderation !== 'VISIBLE') out.push({ action: 'restore', label: 'Restore the opportunity', danger: false, tells: 'sent to the business' });
    return out;
  }

  protected async decide(d: ReportDetail, reason: string): Promise<void> {
    const c = this.choice();
    if (!c) return;
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.decide(d.opportunityId, c.action, reason));
      this.done.set('Done. The decision is in the activity log' + (c.action === 'dismiss' ? '.' : ' and the business was emailed.'));
      this.choice.set(null);
      await this.load();
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      this.detail.set(await firstValueFrom(this.api.report(this.id())));
    } catch (e) {
      this.error.set(messageOf(e));
    }
  }
}
