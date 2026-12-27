import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** The lists staff manage in the back office (schools, fields of study); the forms still accept free text. */
@Injectable({ providedIn: 'root' })
export class ListsApi {
  private readonly http = inject(HttpClient);

  list(name: 'schools' | 'fields'): Observable<string[]> {
    return this.http.get<string[]>(`/api/v1/lists/${name}`);
  }
}
