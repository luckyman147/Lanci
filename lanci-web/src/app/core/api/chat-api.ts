import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ChatConversation, ChatMessage } from './models';

const BASE = '/api/v1/applications';

/** The chat of an accepted application (marketplace-service). The screen asks again every few seconds. */
@Injectable({ providedIn: 'root' })
export class ChatApi {
  private readonly http = inject(HttpClient);

  /** Only the messages newer than `after` when given. */
  messages(applicationId: string, after?: string): Observable<ChatMessage[]> {
    const params = after ? new HttpParams().set('after', after) : undefined;
    return this.http.get<ChatMessage[]>(`${BASE}/${applicationId}/messages`, { params });
  }

  send(applicationId: string, body: string): Observable<ChatMessage> {
    return this.http.post<ChatMessage>(`${BASE}/${applicationId}/messages`, { body });
  }

  markRead(applicationId: string): Observable<void> {
    return this.http.post<void>(`${BASE}/${applicationId}/messages/read`, {});
  }

  conversations(): Observable<ChatConversation[]> {
    return this.http.get<ChatConversation[]>(`${BASE}/conversations`);
  }

  unread(): Observable<{ count: number }> {
    return this.http.get<{ count: number }>(`${BASE}/unread`);
  }
}
