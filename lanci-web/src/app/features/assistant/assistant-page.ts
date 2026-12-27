import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { AssistantStore } from './assistant-store';
import { BriefHelper } from './brief-helper';
import { ChatPanel } from './chat-panel';
import { ConversationList } from './conversation-list';

/** AI-01 for students (outreach and portfolio help), AI-02 for businesses (a brief and a budget range). */
@Component({
  selector: 'app-assistant-page',
  imports: [BriefHelper, ChatPanel, ConversationList],
  providers: [AssistantStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <h1>{{ t('ai_title') }}</h1>
      <p class="muted lead">{{ t(student() ? 'ai_lead_student' : 'ai_lead_business') }}</p>
      <div class="layout">
        <app-conversation-list />
        <div class="stack">
          @if (!student()) { <app-brief-helper /> }
          <app-chat-panel [opportunityId]="title() ? opportunity() : undefined" [opportunityTitle]="title()" />
        </div>
      </div>
    </main>
  `,
  styles: `
    .lead { margin: 4px 0 20px; }
    .layout { display: grid; grid-template-columns: 260px 1fr; gap: 20px; align-items: start; }
    @media (max-width: 800px) { .layout { grid-template-columns: 1fr; } }
  `,
})
export class AssistantPage implements OnInit {
  /** `?opportunity=<id>`: the student asked for help with this opportunity (set by the "Ask the assistant" link). */
  readonly opportunity = input<string | undefined>();

  private readonly store = inject(AssistantStore);
  private readonly market = inject(MarketApi);
  protected readonly t = inject(I18n).t;
  private readonly auth = inject(AuthStore);
  protected readonly student = computed(() => this.auth.can('ai:chat:use'));
  protected readonly title = signal<string | undefined>(undefined);

  async ngOnInit(): Promise<void> {
    await this.store.init(this.student() ? 'student_help' : 'business_brief');
    if (this.opportunity() && this.student()) {
      try {
        this.title.set((await firstValueFrom(this.market.detail(this.opportunity()!))).title);
      } catch {
        this.title.set(undefined); // unknown or not visible: the assistant is then asked without it
      }
    }
  }
}
