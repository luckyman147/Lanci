import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { ReportPage } from '../core/models';
import { messageOf } from '../core/problem';
import { Pager, dateTime, stateClass, words } from './parts';

/** BO-04: opportunities that people reported, the ones with open reports first. */
@Component({
  selector: 'bo-reports',
  imports: [RouterLink, Pager],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">Moderation</span><h1>Reports</h1></header>
    <div class="pg-body">
      <div class="pg-tabs" role="tablist">
        <button type="button" role="tab" class="pg-tab" [attr.aria-selected]="open()" (click)="choose(true)">Open</button>
        <button type="button" role="tab" class="pg-tab" [attr.aria-selected]="!open()" (click)="choose(false)">All reported</button>
      </div>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="sheet pg-table">
        <table>
          <thead><tr><th>Opportunity</th><th>Business</th><th>Reasons</th><th>Reports</th><th>State</th><th>Last report</th><th></th></tr></thead>
          <tbody>
            @for (r of page()?.items ?? []; track r.opportunityId) {
              <tr>
                <td><strong>{{ r.title }}</strong></td>
                <td>{{ r.companyName }}</td>
                <td>@for (reason of r.reasons; track reason) { <span class="tag">{{ words(reason) }}</span> }</td>
                <td>{{ r.openReports }} open of {{ r.totalReports }}</td>
                <td><span class="tag" [class]="'tag ' + state(r.moderation)">{{ words(r.moderation) }}</span></td>
                <td>{{ time(r.lastReportAt) }}</td>
                <td><a class="btn btn-primary" [routerLink]="['/admin/reports', r.opportunityId]">Review</a></td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="empty">{{ loading() ? 'Loading…' : 'No reports here. Reports appear when people flag an opportunity.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      <bo-pager [page]="pageNumber()" [size]="page()?.size ?? 20" [total]="page()?.total ?? 0" (go)="goTo($event)" />
    </div>
  `,
})
export class Reports implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly open = signal(true);
  protected readonly pageNumber = signal(0);
  protected readonly page = signal<ReportPage | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly words = words;
  protected readonly time = dateTime;
  protected readonly state = stateClass;

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected choose(open: boolean): Promise<void> {
    this.open.set(open);
    this.pageNumber.set(0);
    return this.load();
  }

  protected goTo(page: number): Promise<void> {
    this.pageNumber.set(page);
    return this.load();
  }

  private async load(): Promise<void> {
    try {
      this.page.set(await firstValueFrom(this.api.reports(this.open(), this.pageNumber())));
      this.error.set('');
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }
}
