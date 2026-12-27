import { Injectable, computed, signal } from '@angular/core';
import { UserView } from '../api/models';

/**
 * The signed-in session. The access token lives in memory only (never in localStorage); the
 * refresh token is an HTTP-only cookie the browser keeps for us.
 */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  readonly user = signal<UserView | null>(null);
  readonly accessToken = signal<string | null>(null);
  readonly signedIn = computed(() => this.user() !== null);
  readonly initials = computed(() => {
    const p = this.user()?.profile;
    return p ? (p.firstName.charAt(0) + p.lastName.charAt(0)).toUpperCase() : '';
  });

  /** For showing or hiding UI only: the server always decides. */
  can(permission: string): boolean {
    return this.user()?.permissions.includes(permission) ?? false;
  }

  set(accessToken: string, user: UserView): void {
    this.accessToken.set(accessToken);
    this.user.set(user);
  }

  setUser(user: UserView): void {
    this.user.set(user);
  }

  clear(): void {
    this.accessToken.set(null);
    this.user.set(null);
  }
}
