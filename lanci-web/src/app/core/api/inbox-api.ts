import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { InboxView } from './models';

const BASE = '/api/v1/auth/me/inbox';

/** The bell: what happened to the signed-in person, how many are new, and marking them read. */
@Injectable({ providedIn: 'root' })
export class InboxApi {
  private readonly http = inject(HttpClient);

  list(limit = 20): Observable<InboxView> {
    return this.http.get<InboxView>(BASE, { params: { limit } });
  }

  unread(): Observable<{ unread: number }> {
    return this.http.get<{ unread: number }>(`${BASE}/unread-count`);
  }

  markRead(id: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${id}/read`, {});
  }

  markAllRead(): Observable<void> {
    return this.http.post<void>(`${BASE}/read-all`, {});
  }
}
