import { DestroyRef, Injectable, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { InboxApi } from '../../core/api/inbox-api';
import { InboxItem } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';

const EVERY_MS = 60_000;

/**
 * The bell of the header: how many entries are new (asked again every minute while signed in and the tab is
 * visible) and, when the panel is open, the latest entries.
 */
@Injectable({ providedIn: 'root' })
export class InboxStore {
  private readonly api = inject(InboxApi);
  private readonly store = inject(AuthStore);

  readonly unread = signal(0);
  readonly items = signal<InboxItem[]>([]);
  readonly failed = signal(false);
  readonly loading = signal(false);
  private timer: ReturnType<typeof setInterval> | undefined;

  constructor() {
    effect(() => {
      const active = this.store.signedIn();
      clearInterval(this.timer);
      this.unread.set(0);
      this.items.set([]);
      if (!active) return;
      void this.refreshCount();
      this.timer = setInterval(() => {
        if (typeof document === 'undefined' || !document.hidden) void this.refreshCount();
      }, EVERY_MS);
    });
    inject(DestroyRef).onDestroy(() => clearInterval(this.timer));
  }

  async refreshCount(): Promise<void> {
    try {
      this.unread.set((await firstValueFrom(this.api.unread())).unread);
    } catch {
      // the badge is a hint: a failed refresh keeps the last number
    }
  }

  /** Called when the panel opens. */
  async load(): Promise<void> {
    this.loading.set(true);
    this.failed.set(false);
    try {
      const view = await firstValueFrom(this.api.list(20));
      this.items.set(view.items);
      this.unread.set(view.unread);
    } catch {
      this.failed.set(true);
    } finally {
      this.loading.set(false);
    }
  }

  /** Marks one entry read at once on screen; the server is told, and a failure is put right at the next refresh. */
  async read(item: InboxItem): Promise<void> {
    if (item.read) return;
    this.items.update((list) => list.map((i) => (i.id === item.id ? { ...i, read: true } : i)));
    this.unread.update((n) => Math.max(0, n - 1));
    try {
      await firstValueFrom(this.api.markRead(item.id));
    } catch {
      void this.refreshCount();
    }
  }

  async readAll(): Promise<void> {
    this.items.update((list) => list.map((i) => ({ ...i, read: true })));
    this.unread.set(0);
    try {
      await firstValueFrom(this.api.markAllRead());
    } catch {
      void this.refreshCount();
    }
  }
}
