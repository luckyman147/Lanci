import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { AuditEntry, AuditPage } from '../core/models';
import { messageOf } from '../core/problem';
import { Pager, dateTime, words } from './parts';

export const ACTIONS = [
  'STAFF_SIGNED_IN', 'USER_SUSPENDED', 'USER_REACTIVATED', 'VERIFICATION_APPROVED', 'VERIFICATION_REJECTED',
  'VERIFICATION_ESCALATED', 'OPPORTUNITY_HIDDEN', 'OPPORTUNITY_REMOVED', 'OPPORTUNITY_RESTORED', 'REPORTS_DISMISSED',
  'SETTING_CHANGED', 'LIST_ITEM_ADDED', 'LIST_ITEM_UPDATED', 'STAFF_CREATED', 'ROLE_ASSIGNED', 'ROLE_REMOVED',
  'OVERRIDE_GRANTED', 'OVERRIDE_DENIED', 'OVERRIDE_REVOKED',
];

/** "from: 30 · to: 12": what an entry carries besides its reason, in one line. */
export function detailText(entry: Pick<AuditEntry, 'detail' | 'reason'>): string {
  return Object.entries(entry.detail ?? {})
    .filter(([key, value]) => key !== 'reason' && key !== 'note' && value !== null && value !== undefined && typeof value !== 'object')
    .map(([key, value]) => `${key}: ${String(value)}`)
    .join(' · ');
}

/** BO-06: everything staff did, newest first. Read-only. */
@Component({
  selector: 'bo-activity-log',
  imports: [RouterLink, Pager],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">Audit</span><h1>Activity log</h1></header>
    <div class="pg-body">
      <div class="pg-bar">
        <label class="field"><span>Action</span>
          <select class="input" [value]="action()" (change)="set('action', $any($event.target).value)">
            <option value="">All actions</option>
            @for (a of actions; track a) { <option [value]="a">{{ words(a) }}</option> }
          </select></label>
        <label class="field"><span>From</span>
          <input class="input" type="date" [value]="from()" (change)="set('from', $any($event.target).value)" /></label>
        <label class="field"><span>To</span>
          <input class="input" type="date" [value]="to()" (change)="set('to', $any($event.target).value)" /></label>
        <label class="field"><span>About (id)</span>
          <input class="input" type="search" placeholder="Person or opportunity id" [value]="target()"
                 (change)="set('target', $any($event.target).value)" /></label>
      </div>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="sheet pg-table">
        <table>
          <thead><tr><th>When</th><th>Who</th><th>Action</th><th>About</th><th>Reason and details</th></tr></thead>
          <tbody>
            @for (e of page()?.items ?? []; track e.id) {
              <tr>
                <td>{{ time(e.at) }}</td>
                <td>{{ e.actorName ?? 'System' }}</td>
                <td><span class="tag">{{ words(e.action) }}</span></td>
                <td>@if (e.targetType === 'USER' && e.targetId) { <a [routerLink]="['/admin/users', e.targetId]">{{ words(e.targetType) }}</a> }
                  @else if (e.targetType === 'OPPORTUNITY' && e.targetId) { <a [routerLink]="['/admin/reports', e.targetId]">{{ title(e) }}</a> }
                  @else { {{ words(e.targetType) }}{{ e.targetId && e.targetType !== 'VERIFICATION_CASE' ? ': ' + e.targetId : '' }} }</td>
                <td>{{ e.reason ?? '' }}<br /><span class="small">{{ details(e) }}</span></td>
              </tr>
            } @empty {
              <tr><td colspan="5" class="empty">{{ loading() ? 'Loading…' : 'Nothing matches these filters.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      <bo-pager [page]="pageNumber()" [size]="page()?.size ?? 25" [total]="page()?.total ?? 0" (go)="goTo($event)" />
    </div>
  `,
})
export class ActivityLog implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly actions = ACTIONS;
  protected readonly action = signal('');
  protected readonly from = signal('');
  protected readonly to = signal('');
  protected readonly target = signal('');
  protected readonly pageNumber = signal(0);
  protected readonly page = signal<AuditPage | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly words = words;
  protected readonly time = dateTime;
  protected readonly details = detailText;

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected set(field: 'action' | 'from' | 'to' | 'target', value: string): Promise<void> {
    ({ action: this.action, from: this.from, to: this.to, target: this.target })[field].set(value);
    this.pageNumber.set(0);
    return this.load();
  }

  protected goTo(page: number): Promise<void> {
    this.pageNumber.set(page);
    return this.load();
  }

  protected title(e: AuditEntry): string {
    const title = e.detail?.['title'];
    return typeof title === 'string' ? title : 'Opportunity';
  }

  private async load(): Promise<void> {
    try {
      this.page.set(await firstValueFrom(this.api.audit({ action: this.action(), from: this.from(), to: this.to(),
        target: this.target(), page: this.pageNumber() })));
      this.error.set('');
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }
}
