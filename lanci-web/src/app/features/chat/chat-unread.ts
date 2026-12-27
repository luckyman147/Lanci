import { DestroyRef, Injectable, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ChatApi } from '../../core/api/chat-api';
import { AuthStore } from '../../core/auth/auth-store';

const EVERY_MS = 30_000;

/** How many messages wait for the signed-in person; asked again every 30 s while they are signed in. */
@Injectable({ providedIn: 'root' })
export class ChatUnread {
  private readonly api = inject(ChatApi);
  private readonly store = inject(AuthStore);
  readonly count = signal(0);
  private timer: ReturnType<typeof setInterval> | undefined;

  constructor() {
    effect(() => {
      const active = this.store.signedIn() && this.store.can('chat:own:use');
      clearInterval(this.timer);
      this.count.set(0);
      if (!active) return;
      void this.refresh();
      this.timer = setInterval(() => {
        if (typeof document === 'undefined' || !document.hidden) void this.refresh();
      }, EVERY_MS);
    });
    inject(DestroyRef).onDestroy(() => clearInterval(this.timer));
  }

  async refresh(): Promise<void> {
    try {
      this.count.set((await firstValueFrom(this.api.unread())).count);
    } catch {
      // the badge is a hint: a failed refresh keeps the last number
    }
  }
}
