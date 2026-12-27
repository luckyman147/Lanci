import { ChangeDetectionStrategy, Component, ElementRef, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { InboxItem } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { InboxStore } from './inbox-store';
import { inboxLink, inboxSentence } from './inbox-text';

/** The bell of the header, shown only when signed in: a count of what is new and a list to open each entry. */
@Component({
  selector: 'app-notification-bell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:click)': 'outside($event)', '(document:keydown.escape)': 'open.set(false)' },
  template: `
    <button type="button" class="bell" id="bell" [attr.aria-expanded]="open()" aria-haspopup="true"
            [attr.aria-label]="inbox.unread() > 0 ? t('inbox_unread', { n: inbox.unread() }) : t('inbox_title')" (click)="toggle()">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M6 9a6 6 0 0112 0c0 5 2 6.5 2 6.5H4S6 14 6 9z" /><path d="M10 19a2 2 0 004 0" />
      </svg>
      @if (inbox.unread() > 0) { <span class="count" id="bell-count" aria-hidden="true">{{ inbox.unread() > 99 ? '99+' : inbox.unread() }}</span> }
    </button>
    @if (open()) {
      <section class="panel" id="bell-panel" role="dialog" [attr.aria-label]="t('inbox_title')">
        <header class="head">
          <strong>{{ t('inbox_title') }}</strong>
          @if (inbox.unread() > 0) {
            <button type="button" class="all" id="bell-all" (click)="inbox.readAll()">{{ t('inbox_mark_all') }}</button>
          }
        </header>
        @if (inbox.failed()) {
          <p class="note" role="alert">{{ t('inbox_error') }}</p>
        } @else if (inbox.items().length === 0 && !inbox.loading()) {
          <p class="note" id="bell-empty">{{ t('inbox_empty') }}</p>
        }
        <ul class="list">
          @for (item of inbox.items(); track item.id) {
            <li>
              <button type="button" class="entry" [class.new]="!item.read" (click)="go(item)">
                <span class="dot" aria-hidden="true"></span>
                <span class="text">
                  <span class="sentence">{{ sentence(item) }}</span>
                  <span class="when">{{ ago(item.createdAt) }}</span>
                </span>
              </button>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    :host { position: relative; display: inline-flex; }
    .bell { position: relative; display: grid; place-items: center; width: 36px; height: 36px; border: 0; background: transparent;
      color: #cbd2ea; cursor: pointer; border-radius: var(--r-btn); }
    .bell:hover, .bell[aria-expanded='true'] { color: #fff; background: rgba(255, 255, 255, 0.1); }
    .bell:focus-visible { outline: 3px solid #9db8ff; outline-offset: 1px; }
    .count { position: absolute; top: 2px; inset-inline-end: 0; min-width: 17px; height: 17px; padding: 0 4px; border-radius: 9px;
      background: var(--red); color: #fff; font-size: 10.5px; font-weight: 700; line-height: 17px; text-align: center; }
    .panel { position: absolute; top: calc(100% + 10px); inset-inline-end: 0; z-index: 950; width: min(380px, calc(100vw - 24px));
      max-height: min(520px, calc(100vh - 90px)); overflow-y: auto; background: #fff; color: var(--ink);
      border: 1px solid var(--rule); border-top: 2px solid var(--ink); box-shadow: 0 8px 28px rgba(11, 16, 48, 0.2); }
    .head { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding: 12px 16px; border-bottom: 1px solid var(--rule); }
    .all { border: 0; background: none; color: var(--blue); font: inherit; font-size: 13px; font-weight: 600; cursor: pointer; padding: 0; }
    .note { padding: 24px 16px; color: var(--muted); text-align: center; }
    .list { list-style: none; margin: 0; padding: 0; }
    .entry { display: flex; gap: 10px; align-items: flex-start; width: 100%; text-align: start; border: 0; border-bottom: 1px solid var(--rule);
      background: #fff; font: inherit; color: var(--ink); padding: 12px 16px; cursor: pointer; }
    .entry:hover, .entry:focus-visible { background: #f4f6fb; outline: none; }
    .entry.new { background: #f3f7ff; }
    .entry.new:hover { background: #e8efff; }
    .dot { flex: none; width: 8px; height: 8px; margin-top: 7px; border-radius: 50%; background: transparent; }
    .entry.new .dot { background: var(--blue); }
    .text { display: grid; gap: 2px; min-width: 0; }
    .sentence { font-size: 14px; line-height: 1.4; }
    .entry.new .sentence { font-weight: 600; }
    .when { font-size: 12px; color: var(--muted); }
  `,
})
export class NotificationBell {
  protected readonly inbox = inject(InboxStore);
  private readonly i18n = inject(I18n);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly t = this.i18n.t;
  protected readonly open = signal(false);

  protected toggle(): void {
    this.open.update((v) => !v);
    if (this.open()) void this.inbox.load();
  }

  protected outside(event: Event): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) this.open.set(false);
  }

  protected sentence(item: InboxItem): string {
    const { key, params } = inboxSentence(item);
    return this.i18n.has(key) ? this.t(key, params) : this.t('inbox_generic');
  }

  protected async go(item: InboxItem): Promise<void> {
    this.open.set(false);
    void this.inbox.read(item);
    await this.router.navigateByUrl(inboxLink(item));
  }

  /** "5 minutes ago", "yesterday": in the person's language. */
  protected ago(iso: string): string {
    const seconds = Math.round((new Date(iso).getTime() - Date.now()) / 1000);
    const rtf = new Intl.RelativeTimeFormat(this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang(), { numeric: 'auto' });
    const abs = Math.abs(seconds);
    if (abs < 60) return rtf.format(0, 'second');
    if (abs < 3600) return rtf.format(Math.round(seconds / 60), 'minute');
    if (abs < 86_400) return rtf.format(Math.round(seconds / 3600), 'hour');
    return rtf.format(Math.round(seconds / 86_400), 'day');
  }
}
