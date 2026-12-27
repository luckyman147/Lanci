import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ChatApi } from '../../core/api/chat-api';
import { ChatConversation } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

/** The open conversations of the signed-in student or business, newest first. */
@Component({
  selector: 'app-chat-list',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <h1>{{ t('chat_list_title') }}</h1>
      <p class="muted">{{ t('chat_list_lead') }}</p>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (items(); as list) {
        @if (list.length === 0) { <div class="sheet"><p class="muted">{{ t('chat_list_empty') }}</p></div> }
        <ul class="list">
          @for (c of list; track c.applicationId) {
            <li class="sheet">
              <a class="row between" [routerLink]="['/app/chat', c.applicationId]">
                <span>
                  <strong>{{ c.otherName }}</strong>
                  <span class="small muted"> · {{ c.opportunityTitle }}</span>
                  @if (c.lastBody) { <span class="small last">{{ c.lastBody }}</span> }
                </span>
                @if (c.unread > 0) { <span class="tag ok">{{ t('chat_unread', { n: c.unread }) }}</span> }
              </a>
            </li>
          }
        </ul>
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 14px; }
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 10px; }
    .between { justify-content: space-between; align-items: center; color: inherit; }
    .last { display: block; max-width: 520px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  `,
})
export class ChatList implements OnInit {
  private readonly api = inject(ChatApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<ChatConversation[] | null>(null);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await firstValueFrom(this.api.conversations()));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }
}
