import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { DocKind, VerificationDetails, VerificationState } from '../../core/api/models';
import { VerificationApi } from '../../core/api/verification-api';
import { AuthStore } from '../../core/auth/auth-store';

/** The student's verification as the three pages share it. Every call replaces the whole state. */
@Injectable({ providedIn: 'root' })
export class VerificationStore {
  private readonly api = inject(VerificationApi);

  readonly state = signal<VerificationState | null>(null);
  readonly status = computed(() => this.state()?.status ?? null);

  constructor() {
    const auth = inject(AuthStore);
    // never show one student's case to the next person who signs in on this browser
    effect(() => {
      if (!auth.signedIn()) {
        this.state.set(null);
      }
    });
  }

  async load(): Promise<VerificationState> {
    return this.keep(this.api.status());
  }

  saveDetails(details: VerificationDetails): Promise<VerificationState> {
    return this.keep(this.api.saveDetails(details));
  }

  acceptConsent(version: string): Promise<VerificationState> {
    return this.keep(this.api.acceptConsent(version));
  }

  upload(kind: DocKind, file: File): Promise<VerificationState> {
    return this.keep(this.api.upload(kind, file));
  }

  submit(): Promise<VerificationState> {
    return this.keep(this.api.submit());
  }

  restart(): Promise<VerificationState> {
    return this.keep(this.api.restart());
  }

  private async keep(call: ReturnType<VerificationApi['status']>): Promise<VerificationState> {
    const next = await firstValueFrom(call);
    this.state.set(next);
    return next;
  }
}
