import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { AiBrief, AiFill, AiFillForm, AiConversation, AiMessage, AiPurpose, AiReply, MarketType } from './models';

const BASE = '/api/v1/ai';

/** ai-service: the assistant. The answer comes back whole (the API can also stream it as events). */
@Injectable({ providedIn: 'root' })
export class AiApi {
  private readonly http = inject(HttpClient);

  conversations(): Observable<AiConversation[]> {
    return this.http.get<AiConversation[]>(`${BASE}/conversations`);
  }

  create(purpose: AiPurpose): Observable<AiConversation> {
    return this.http.post<AiConversation>(`${BASE}/conversations`, { purpose });
  }

  messages(id: string): Observable<AiConversation & { messages: AiMessage[] }> {
    return this.http.get<AiConversation & { messages: AiMessage[] }>(`${BASE}/conversations/${id}`);
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/conversations/${id}`);
  }

  /** `opportunityId` and `shareProfile` are the user's own choices to share context with the assistant. */
  send(id: string, content: string, context: { opportunityId?: string; shareProfile?: boolean }): Observable<AiReply> {
    return this.http.post<AiReply>(`${BASE}/conversations/${id}/messages`, { content, ...context });
  }

  usage(): Observable<{ limit: number; used: number; remaining: number }> {
    return this.http.get<{ limit: number; used: number; remaining: number }>(`${BASE}/usage`);
  }

  /** A draft for one field of a form; the person reads and edits it before anything is sent. */
  fill(form: AiFillForm, fields: Record<string, string>, opportunityId?: string): Observable<AiFill> {
    return this.http.post<AiFill>(`${BASE}/fill`, { form, fields, ...(opportunityId && { opportunityId }) });
  }

  brief(idea: string, type: MarketType | '', city: string): Observable<AiBrief> {
    return this.http.post<AiBrief>(`${BASE}/briefs`, { idea, type: type || undefined, city: city || undefined });
  }
}
