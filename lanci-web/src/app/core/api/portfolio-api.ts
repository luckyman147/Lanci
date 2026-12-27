import { HttpClient, HttpEvent } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CvInfo, LinkKind, ProfileLink, Project, ProjectForm, ProjectLink } from './models';

const BASE = '/api/v1/portfolio';

/** The portfolio of marketplace-service: a student's own projects, and what others may see of them. */
@Injectable({ providedIn: 'root' })
export class PortfolioApi {
  private readonly http = inject(HttpClient);

  links(): Observable<ProfileLink[]> {
    return this.http.get<ProfileLink[]>(`${BASE}/links`);
  }

  linksOf(studentId: string): Observable<ProfileLink[]> {
    return this.http.get<ProfileLink[]>(`${BASE}/students/${studentId}/links`);
  }

  addLink(kind: LinkKind, label: string, url: string): Observable<ProfileLink> {
    return this.http.post<ProfileLink>(`${BASE}/links`, { kind, label, url });
  }

  removeLink(id: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/links/${id}`);
  }

  mine(): Observable<Project[]> {
    return this.http.get<Project[]>(`${BASE}/projects`);
  }

  ofStudent(studentId: string): Observable<Project[]> {
    return this.http.get<Project[]>(`${BASE}/students/${studentId}/projects`);
  }

  create(form: ProjectForm): Observable<Project> {
    return this.http.post<Project>(`${BASE}/projects`, this.body(form));
  }

  edit(id: string, form: ProjectForm): Observable<Project> {
    return this.http.put<Project>(`${BASE}/projects/${id}`, this.body(form));
  }

  setVisible(id: string, visible: boolean): Observable<Project> {
    return this.http.put<Project>(`${BASE}/projects/${id}/visibility`, { visible });
  }

  remove(id: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/projects/${id}`);
  }

  /** The browser sets the multipart content type (with its boundary) itself. */
  addImage(id: string, file: File): Observable<HttpEvent<{ id: string; url: string }>> {
    const data = new FormData();
    data.append('file', file);
    return this.http.post<{ id: string; url: string }>(`${BASE}/projects/${id}/images`, data,
      { reportProgress: true, observe: 'events' });
  }

  addProjectLink(id: string, kind: ProjectLink['kind'], url: string): Observable<ProjectLink> {
    return this.http.post<ProjectLink>(`${BASE}/projects/${id}/links`, { kind, url });
  }

  removeProjectLink(id: string, linkId: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/projects/${id}/links/${linkId}`);
  }

  cv(): Observable<CvInfo> {
    return this.http.get<CvInfo>(`${BASE}/cv`);
  }

  /** The student's own CV file, to preview it (the API needs the token, so an address in the page would not work). */
  cvFile(): Observable<Blob> {
    return this.http.get(`${BASE}/cv/file`, { responseType: 'blob' });
  }

  uploadCv(file: File): Observable<HttpEvent<CvInfo>> {
    const data = new FormData();
    data.append('file', file);
    return this.http.put<CvInfo>(`${BASE}/cv`, data, { reportProgress: true, observe: 'events' });
  }

  removeCv(): Observable<void> {
    return this.http.delete<void>(`${BASE}/cv`);
  }

  removeImage(id: string, imageId: string): Observable<void> {
    return this.http.delete<void>(`${BASE}/projects/${id}/images/${imageId}`);
  }

  /** "logo, print" becomes ["logo", "print"]; empty pieces are dropped. */
  private body(form: ProjectForm): Record<string, unknown> {
    const tags = form.tags.split(',').map((t) => t.trim()).filter(Boolean);
    return { title: form.title, description: form.description, link: form.link || undefined, tags,
      visible: form.visible };
  }
}
