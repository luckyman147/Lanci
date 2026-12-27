import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { I18n } from '../../core/i18n/i18n';
import { AssistantStore } from './assistant-store';

/** AI-05: my conversations, to open again or delete (the server removes them for good). */
@Component({
  selector: 'app-conversation-list',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <aside class="sheet stack" [attr.aria-label]="t('ai_history')">
      <div class="row top">
        <h2>{{ t('ai_history') }}</h2>
        <button type="button" class="btn" (click)="store.startNew()">{{ t('ai_new_chat') }}</button>
      </div>
      <ul class="list">
        @for (c of store.conversations(); track c.id) {
          <li class="row" [class.current]="c.id === store.currentId()">
            <button type="button" class="open" (click)="store.open(c.id)">{{ label(c.createdAt) }}</button>
            <button type="button" class="btn del" [attr.aria-label]="t('ai_delete')" (click)="remove(c.id)">×</button>
          </li>
        } @empty {
          <li class="muted small">{{ t('ai_history_empty') }}</li>
        }
      </ul>
    </aside>
  `,
  styles: `
    .top { justify-content: space-between; }
    h2 { font-size: 16px; }
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 6px; }
    .list li { justify-content: space-between; flex-wrap: nowrap; border-radius: var(--r-field); padding: 2px 4px; }
    .list li.current { background: #e8efff; }
    .open { all: unset; cursor: pointer; flex: 1; font-size: 13.5px; padding: 6px 8px; }
    .del { padding: 2px 10px; font-size: 16px; }
  `,
})
export class ConversationList {
  protected readonly store = inject(AssistantStore);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected label(iso: string): string {
    const locale = this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang();
    return this.t('ai_conversation', {
      date: new Intl.DateTimeFormat(locale, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
        .format(new Date(iso)),
    });
  }

  protected remove(id: string): void {
    if (confirm(this.t('ai_confirm_delete'))) void this.store.remove(id);
  }
}
