import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { SessionResponse, UserView } from './models';
import { problemOf } from './problem';

const AUTH = '/api/v1/auth';
/** Only a hint that this browser had a session; the refresh cookie itself is HTTP-only. */
const HINT = 'lanci.bo.session';

/** What the sign-in form must do next. */
export type SignInStep =
  | { kind: 'signed-in' }
  | { kind: 'code' }
  | { kind: 'enrol'; enrolmentToken: string };

/** The team member's session: sign-in with a second step, refresh, sign-out. Tokens stay in memory. */
@Injectable({ providedIn: 'root' })
export class Session {
  private readonly http = inject(HttpClient);
  private inflight: Promise<boolean> | undefined;

  readonly user = signal<UserView | null>(null);
  readonly accessToken = signal<string | null>(null);
  readonly signedIn = computed(() => this.user() !== null);
  readonly initials = computed(() => {
    const p = this.user()?.profile;
    return p ? (p.firstName.charAt(0) + p.lastName.charAt(0)).toUpperCase() : '';
  });

  /** For showing or hiding screens only; the server decides on every call. */
  can(permission: string): boolean {
    return this.user()?.permissions.includes(permission) ?? false;
  }

  async restore(): Promise<void> {
    if (localStorage.getItem(HINT) === '1') {
      await this.refresh();
    }
  }

  async signIn(email: string, password: string, otp?: string): Promise<SignInStep> {
    try {
      const body = otp ? { email, password, otp } : { email, password };
      await this.accept(await firstValueFrom(this.http.post<SessionResponse>(`${AUTH}/login`, body)));
      return { kind: 'signed-in' };
    } catch (e) {
      const problem = problemOf(e);
      if (problem.code === 'MFA_REQUIRED') return { kind: 'code' };
      if (problem.code === 'MFA_ENROLMENT_REQUIRED' && problem.enrolmentToken) {
        return { kind: 'enrol', enrolmentToken: problem.enrolmentToken };
      }
      throw e;
    }
  }

  /** First sign-in of a team member: the server gives the secret to put in an authenticator app. */
  setupAuthenticator(enrolmentToken: string): Promise<{ otpauthUri: string; secret: string }> {
    return firstValueFrom(this.http.post<{ otpauthUri: string; secret: string }>(`${AUTH}/totp/setup`, {},
      { headers: { Authorization: `Bearer ${enrolmentToken}` } }));
  }

  async activateAuthenticator(enrolmentToken: string, code: string): Promise<void> {
    await this.accept(await firstValueFrom(this.http.post<SessionResponse>(`${AUTH}/totp/activate`, { code },
      { headers: { Authorization: `Bearer ${enrolmentToken}` } })));
  }

  async signOut(): Promise<void> {
    try {
      await firstValueFrom(this.http.post<void>(`${AUTH}/logout`, {}));
    } catch (e) {
      if (!(e instanceof HttpErrorResponse)) throw e;
    } finally {
      this.end();
    }
  }

  /** One refresh at a time: parallel calls share it, and tabs take turns (the cookie is shared). */
  refresh(): Promise<boolean> {
    this.inflight ??= this.locked(() => this.refreshNow()).finally(() => (this.inflight = undefined));
    return this.inflight;
  }

  private async refreshNow(): Promise<boolean> {
    try {
      await this.accept(await firstValueFrom(this.http.post<SessionResponse>(`${AUTH}/refresh`, {})));
      return true;
    } catch {
      this.end();
      return false;
    }
  }

  private async accept(session: SessionResponse): Promise<void> {
    this.accessToken.set(session.accessToken);
    const user = session.user ?? (await firstValueFrom(this.http.get<UserView>(`${AUTH}/me`)));
    this.user.set(user);
    localStorage.setItem(HINT, '1');
  }

  private end(): void {
    this.accessToken.set(null);
    this.user.set(null);
    localStorage.removeItem(HINT);
  }

  private locked<T>(work: () => Promise<T>): Promise<T> {
    const locks = (navigator as Navigator & { locks?: LockManager }).locks;
    return locks ? (locks.request('lanci-bo-refresh', work) as Promise<T>) : work();
  }
}
