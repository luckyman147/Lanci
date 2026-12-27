import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { NotificationCategory, NotificationsView } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { Dictionary } from '../../core/i18n/fr';

/** Which of these emails each kind of account can receive. */
const FOR_ROLE: Record<'STUDENT' | 'BUSINESS', NotificationCategory[]> = {
  STUDENT: ['VERIFICATION', 'APPLICATIONS', 'MESSAGES', 'JOBS'],
  BUSINESS: ['APPLICATIONS', 'MESSAGES', 'JOBS', 'MODERATION'],
};

/** Settings, Notifications: a switch for each kind of email. Security emails are always sent. */
@Component({
  selector: 'app-notification-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="stack section" aria-labelledby="nt-title">
      <h2 id="nt-title">{{ t('nt_title') }}</h2>
      <p class="muted measure">{{ t('nt_lead') }}</p>
      @if (saved()) { <div class="alert ok" role="status">{{ t('nt_saved') }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

      <ul class="list">
        @for (item of items(); track item.category) {
          <li class="row">
            <div class="text">
              <label [for]="'nt-' + item.category" class="name">{{ t(key(item.category, false)) }}</label>
              <span class="hint">{{ t(key(item.category, true)) }}</span>
            </div>
            <input type="checkbox" role="switch" class="switch" [id]="'nt-' + item.category" [checked]="item.enabled"
                   [disabled]="busy()" (change)="toggle(item.category, $any($event.target))" />
          </li>
        }
      </ul>
      <p class="hint">{{ t('nt_always') }}</p>
    </section>
  `,
  styles: `
    :host { display: block; padding: 28px; }
    .list { list-style: none; margin: 0; padding: 0; border-top: 1px solid var(--rule); }
    .row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 0; border-bottom: 1px solid var(--rule); }
    .text { display: grid; gap: 2px; }
    .name { font-weight: 600; }
    .switch { width: 44px; height: 24px; accent-color: var(--blue); cursor: pointer; flex: none; }
  `,
})
export class NotificationSettings implements OnInit {
  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  private readonly store = inject(AuthStore);
  protected readonly t = this.i18n.t;

  protected readonly view = signal<NotificationsView | null>(null);
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal('');

  /** Only the kinds this account can receive (a student gets no moderation emails, a business no verification). */
  protected readonly items = computed(() => {
    const roles = this.store.user()?.roles ?? [];
    const shown = new Set<NotificationCategory>(
      roles.includes('BUSINESS') ? FOR_ROLE.BUSINESS : FOR_ROLE.STUDENT);
    return (this.view()?.categories ?? []).filter((c) => shown.has(c.category));
  });

  ngOnInit(): void {
    void this.run(async () => this.view.set(await firstValueFrom(this.api.notifications())));
  }

  protected key(category: NotificationCategory, description: boolean): keyof Dictionary {
    return `nt_${category}${description ? '_d' : ''}` as keyof Dictionary;
  }

  protected toggle(category: NotificationCategory, box: HTMLInputElement): void {
    const enabled = box.checked;
    void this.run(async () => {
      try {
        this.view.set(await firstValueFrom(this.api.setNotification(category, enabled)));
        this.saved.set(true);
      } catch (e) {
        box.checked = !enabled; // the switch goes back: the server kept the old value
        throw e;
      }
    });
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.saved.set(false);
    this.error.set('');
    try {
      await work();
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
      // show what the server really has, not the switch the person just flipped
      try {
        this.view.set(await firstValueFrom(this.api.notifications()));
      } catch {
        // the first error message stays
      }
    } finally {
      this.busy.set(false);
    }
  }
}
