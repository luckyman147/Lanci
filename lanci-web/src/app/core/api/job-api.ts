import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { JobView, Reviews } from './models';

/** The job after the acceptance (marketplace-service): deliver, confirm or send back, then review. */
@Injectable({ providedIn: 'root' })
export class JobApi {
  private readonly http = inject(HttpClient);

  job(applicationId: string): Observable<JobView> {
    return this.http.get<JobView>(`/api/v1/applications/${applicationId}/job`);
  }

  deliver(applicationId: string, note: string, link: string): Observable<void> {
    return this.http.post<void>(`/api/v1/applications/${applicationId}/delivery`, { note, link });
  }

  confirm(applicationId: string): Observable<void> {
    return this.http.post<void>(`/api/v1/business/applications/${applicationId}/confirm`, {});
  }

  requestChanges(applicationId: string, note: string): Observable<void> {
    return this.http.post<void>(`/api/v1/business/applications/${applicationId}/changes`, { note });
  }

  review(applicationId: string, stars: number, comment: string): Observable<void> {
    return this.http.post<void>(`/api/v1/applications/${applicationId}/review`, { stars, comment });
  }

  studentReviews(studentId: string): Observable<Reviews> {
    return this.http.get<Reviews>(`/api/v1/reviews/students/${studentId}`);
  }

  companyReviews(companyId: string): Observable<Reviews> {
    return this.http.get<Reviews>(`/api/v1/reviews/companies/${companyId}`);
  }
}
