import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, InjectionToken, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../api/auth-api';
import { EmailCodeSent, RegisterRequest, SecondFactorMethod, SessionResponse, TotpSetup } from '../api/models';
import { problemOf } from '../api/problem';
import { AuthStore } from './auth-store';

/**
 * Only a hint that this browser had a session. The refresh cookie is HTTP-only, so the app cannot
 * see it; without the hint a signed-out visitor would trigger a pointless refresh on every page.
 * It holds no token and no personal data.
 */
const HINT_KEY = 'lanci.session';

/** Pauses (ms) before the retries of a refresh that failed for a passing reason. Tests make them zero. */
export const REFRESH_RETRY_DELAYS = new InjectionToken<number[]>('REFRESH_RETRY_DELAYS', {
  factory: () => [400, 1200],
});

/** The password was right and the person turned the second step on: what is needed to finish signing in. */
export interface SecondStep {
  challengeToken: string;
  methods: SecondFactorMethod[];
  preferred: SecondFactorMethod;
}

/** A team member's sign-in needs one more thing: the authenticator code, or (first time) the setup of the app. */
export type StaffStep = { staff: 'code' } | { staff: 'enrol'; enrolmentToken: string };

/** Sign-in, sign-out and keeping the session alive. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(AuthApi);
  private readonly store = inject(AuthStore);
  private readonly retryDelays = inject(REFRESH_RETRY_DELAYS);
  private inflight: Promise<boolean> | undefined;

  /**
   * Runs before the first navigation, so guards see the restored session and a reload does not
   * bounce a signed-in user to the sign-in page.
   */
  async restoreSession(): Promise<void> {
    if (this.hasHint()) {
      await this.refresh();
    }
  }

  register(body: RegisterRequest) {
    return firstValueFrom(this.api.register(body));
  }

  /** @returns null when signed in, or the second step still to do (a student or business that turned it on) */
  async signIn(email: string, password: string, otp?: string): Promise<SecondStep | StaffStep | null> {
    try {
      await this.accept(await firstValueFrom(this.api.login(email, password, otp)));
      return null;
    } catch (error) {
      const problem = problemOf(error);
      if (problem.code === 'MFA_REQUIRED' && !problem.challengeToken) {
        if (otp) throw error; // a wrong code is an answer, not a new step
        return { staff: 'code' };
      }
      if (problem.code === 'MFA_ENROLMENT_REQUIRED' && problem.enrolmentToken) {
        return { staff: 'enrol', enrolmentToken: problem.enrolmentToken };
      }
      if (problem.code === 'MFA_REQUIRED' && problem.challengeToken) {
        const methods = problem.methods ?? ['EMAIL'];
        return { challengeToken: problem.challengeToken, methods, preferred: problem.preferredMethod ?? methods[0] };
      }
      throw error;
    }
  }

  startStaffTotp(enrolmentToken: string): Promise<TotpSetup> {
    return firstValueFrom(this.api.startStaffTotp(enrolmentToken));
  }

  async activateStaffTotp(enrolmentToken: string, code: string): Promise<void> {
    await this.accept(await firstValueFrom(this.api.activateStaffTotp(enrolmentToken, code)));
  }

  sendSecondStepCode(challengeToken: string): Promise<EmailCodeSent> {
    return firstValueFrom(this.api.sendSecondStepCode(challengeToken));
  }

  async verifySecondStep(challengeToken: string, method: SecondFactorMethod, code: string): Promise<void> {
    await this.accept(await firstValueFrom(this.api.verifySecondStep(challengeToken, method, code)));
  }

  async signOut(): Promise<void> {
    try {
      await firstValueFrom(this.api.logout());
    } finally {
      this.end();
    }
  }

  /**
   * One refresh at a time. Parallel 401s share the same promise, and a browser lock makes tabs take
   * turns: the cookie is shared by all tabs, so the second tab then presents the already rotated
   * cookie instead of replaying the old one (which the server would treat as theft).
   */
  refresh(): Promise<boolean> {
    this.inflight ??= this.withTabLock(() => this.refreshNow()).finally(() => {
      this.inflight = undefined;
    });
    return this.inflight;
  }

  /**
   * Only a real "no" from the server ends the session: a 401 means the refresh token is unknown, expired or
   * was replayed. A rate limit (429), a server or gateway problem (5xx) or a lost connection says nothing about
   * the session, so it is retried a couple of times and otherwise left for the next try (the cookie is still
   * good and the hint stays, so a reload tries again instead of asking the user to sign in).
   */
  private async refreshNow(): Promise<boolean> {
    for (let attempt = 0; ; attempt++) {
      try {
        await this.accept(await firstValueFrom(this.api.refresh()));
        return true;
      } catch (error) {
        const status = error instanceof HttpErrorResponse ? error.status : 0;
        if (status !== 0 && status !== 429 && status < 500) {
          this.end();
          return false;
        }
        if (attempt >= this.retryDelays.length) {
          this.store.clear();
          return false;
        }
        await new Promise((resolve) => setTimeout(resolve, this.retryDelays[attempt]));
      }
    }
  }

  private async accept(session: SessionResponse): Promise<void> {
    this.store.accessToken.set(session.accessToken);
    const user = session.user ?? (await firstValueFrom(this.api.me()));
    this.store.set(session.accessToken, user);
    this.setHint(true);
  }

  private end(): void {
    this.store.clear();
    this.setHint(false);
  }

  private hasHint(): boolean {
    try {
      return localStorage.getItem(HINT_KEY) === '1';
    } catch {
      return true; // storage blocked: try anyway, a failed refresh is harmless
    }
  }

  private setHint(on: boolean): void {
    try {
      if (on) {
        localStorage.setItem(HINT_KEY, '1');
      } else {
        localStorage.removeItem(HINT_KEY);
      }
    } catch {
      // ignored: the hint is an optimisation only
    }
  }

  private withTabLock<T>(work: () => Promise<T>): Promise<T> {
    const locks = (navigator as Navigator & { locks?: LockManager }).locks;
    return locks ? (locks.request('lanci-refresh', work) as Promise<T>) : work();
  }
}
