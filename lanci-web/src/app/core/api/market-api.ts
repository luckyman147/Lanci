import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Applicant, ApplicationStatus, Company, MarketMode, MarketType, MyApplication, Opportunity, OpportunityForm, Page,
} from './models';

/** Everything marketplace-service offers: browse, apply, and the business's own pages. */
@Injectable({ providedIn: 'root' })
export class MarketApi {
  private readonly http = inject(HttpClient);

  list(filter: { q?: string; city?: string; type?: MarketType | ''; mode?: MarketMode | '' }, page: number, size: number)
    : Observable<Page<Opportunity>> {
    let params = new HttpParams().set('page', page).set('size', size);
    for (const [key, value] of Object.entries(filter)) {
      if (value) params = params.set(key, value);
    }
    return this.http.get<Page<Opportunity>>('/api/v1/opportunities', { params });
  }

  detail(id: string): Observable<Opportunity> {
    return this.http.get<Opportunity>(`/api/v1/opportunities/${id}`);
  }

  /** `offerPrice` is what the student asks (TND, optional); `attachCv` attaches the CV kept on the profile. */
  apply(id: string, message: string, offerPrice: number | null = null, attachCv = true): Observable<{ id: string }> {
    const body: Record<string, unknown> = { message, attachCv };
    if (offerPrice !== null) body['offerPrice'] = offerPrice;
    return this.http.post<{ id: string }>(`/api/v1/opportunities/${id}/applications`, body);
  }

  /** Tell the staff about an opportunity that looks wrong. One report per person and opportunity. */
  report(id: string, reason: string, details: string): Observable<void> {
    return this.http.post<void>(`/api/v1/opportunities/${id}/report`, { reason, details });
  }

  myApplications(): Observable<MyApplication[]> {
    return this.http.get<MyApplication[]>('/api/v1/applications/mine');
  }

  company(): Observable<Company> {
    return this.http.get<Company>('/api/v1/company/me');
  }

  saveCompany(company: Company): Observable<Company> {
    return this.http.put<Company>('/api/v1/company/me', company);
  }

  mine(): Observable<Opportunity[]> {
    return this.http.get<Opportunity[]>('/api/v1/business/opportunities');
  }

  one(id: string): Observable<Opportunity> {
    return this.http.get<Opportunity>(`/api/v1/business/opportunities/${id}`);
  }

  post(form: OpportunityForm): Observable<Opportunity> {
    return this.http.post<Opportunity>('/api/v1/business/opportunities', this.body(form));
  }

  edit(id: string, form: OpportunityForm): Observable<Opportunity> {
    return this.http.put<Opportunity>(`/api/v1/business/opportunities/${id}`, this.body(form));
  }

  change(id: string, action: 'pause' | 'resume' | 'close'): Observable<Opportunity> {
    return this.http.post<Opportunity>(`/api/v1/business/opportunities/${id}/${action}`, {});
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`/api/v1/business/opportunities/${id}`);
  }

  applicants(id: string): Observable<Applicant[]> {
    return this.http.get<Applicant[]>(`/api/v1/business/opportunities/${id}/applications`);
  }

  /** The CV of one candidate (PDF). Only the owner of the opportunity may ask; the token goes in the header. */
  candidateCv(applicationId: string): Observable<Blob> {
    return this.http.get(`/api/v1/business/applications/${applicationId}/cv`, { responseType: 'blob' });
  }

  answer(applicationId: string, status: ApplicationStatus): Observable<void> {
    return this.http.post<void>(`/api/v1/business/applications/${applicationId}/answer`, { status });
  }

  /** Empty budget fields are sent as nothing, not as zero. */
  private body(form: OpportunityForm): Record<string, unknown> {
    return { ...form, budgetMin: form.budgetMin ?? undefined, budgetMax: form.budgetMax ?? undefined,
      type: form.type || undefined, mode: form.mode || undefined };
  }
}
