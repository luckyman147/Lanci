import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AdminUserDetail, AdminUserPage, AiStats, AuditFilters, AuditPage, IdentityStats, ListItem, ListName,
  MarketStats, ReportAction, ReportDetail, ReportPage, Setting,
} from './models';

const ADMIN = '/api/v1/admin';

/** Users, activity log, settings, reports and counters: what the pages beyond the verification queue call. */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);

  // identity-service
  users(q: string, role: string, status: string, page: number): Observable<AdminUserPage> {
    let params = new HttpParams().set('page', page);
    if (q.trim()) params = params.set('q', q.trim());
    if (role) params = params.set('role', role);
    if (status) params = params.set('status', status);
    return this.http.get<AdminUserPage>(`${ADMIN}/users`, { params });
  }

  user(id: string): Observable<AdminUserDetail> {
    return this.http.get<AdminUserDetail>(`${ADMIN}/users/${id}`);
  }

  suspend(id: string, reason: string): Observable<void> {
    return this.http.post<void>(`${ADMIN}/users/${id}/suspend`, { reason });
  }

  reactivate(id: string, reason: string): Observable<void> {
    return this.http.post<void>(`${ADMIN}/users/${id}/reactivate`, { reason });
  }

  identityStats(): Observable<IdentityStats> {
    return this.http.get<IdentityStats>(`${ADMIN}/stats`);
  }

  audit(filters: AuditFilters, size = 25): Observable<AuditPage> {
    let params = new HttpParams().set('page', filters.page ?? 0).set('size', size);
    for (const key of ['action', 'target', 'from', 'to'] as const) {
      const value = filters[key]?.trim();
      if (value) params = params.set(key, value);
    }
    return this.http.get<AuditPage>(`${ADMIN}/audit`, { params });
  }

  settings(): Observable<Setting[]> {
    return this.http.get<Setting[]>(`${ADMIN}/settings`);
  }

  changeSetting(key: string, value: number): Observable<Setting> {
    return this.http.put<Setting>(`${ADMIN}/settings/${key}`, { value });
  }

  listItems(list: ListName): Observable<ListItem[]> {
    return this.http.get<ListItem[]>(`${ADMIN}/lists/${list}`);
  }

  addListItem(list: ListName, value: string): Observable<ListItem> {
    return this.http.post<ListItem>(`${ADMIN}/lists/${list}`, { value });
  }

  changeListItem(list: ListName, id: string, change: { value?: string; active?: boolean }): Observable<ListItem> {
    return this.http.patch<ListItem>(`${ADMIN}/lists/${list}/${id}`, change);
  }

  // marketplace-service
  marketStats(): Observable<MarketStats> {
    return this.http.get<MarketStats>(`${ADMIN}/marketplace/stats`);
  }

  reports(open: boolean, page: number): Observable<ReportPage> {
    return this.http.get<ReportPage>(`${ADMIN}/reports`, { params: new HttpParams().set('open', open).set('page', page) });
  }

  report(opportunityId: string): Observable<ReportDetail> {
    return this.http.get<ReportDetail>(`${ADMIN}/reports/${opportunityId}`);
  }

  decide(opportunityId: string, action: ReportAction, reason: string): Observable<void> {
    return this.http.post<void>(`${ADMIN}/reports/${opportunityId}/${action}`, { reason });
  }

  // ai-service
  aiStats(): Observable<AiStats> {
    return this.http.get<AiStats>('/api/v1/ai/admin/stats');
  }
}
