import { HttpEvent, HttpEventType } from '@angular/common/http';
import { WritableSignal } from '@angular/core';
import { Observable } from 'rxjs';

/**
 * Follows an upload that reports progress (an `observe: 'events'` request): `progress` goes from 0 to 100 while the
 * file is sent and back to null when it is done or failed; the promise gives the answer of the server.
 */
export function followUpload<T>(events: Observable<HttpEvent<T>>, progress: WritableSignal<number | null>): Promise<T> {
  progress.set(0);
  return new Promise<T>((resolve, reject) => {
    events.subscribe({
      next: (event) => {
        if (event.type === HttpEventType.UploadProgress && event.total) {
          progress.set(Math.min(100, Math.round((100 * event.loaded) / event.total)));
        } else if (event.type === HttpEventType.Response) {
          progress.set(100);
          resolve(event.body as T);
        }
      },
      error: (error: unknown) => {
        progress.set(null);
        reject(error);
      },
      complete: () => progress.set(null),
    });
  });
}
