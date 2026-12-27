import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, OnInit, inject, input, signal,
  viewChild } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ChatApi } from '../../core/api/chat-api';
import { ChatMessage } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { JobPanel } from './job-panel';

const POLL_VISIBLE_MS = 4_000;
const POLL_HIDDEN_MS = 20_000;
const MAX_BODY = 2000;

/** The thread of one accepted application. The screen asks for what is new every few seconds while it is open. */
@Component({
  selector: 'app-chat-page',
  imports: [RouterLink, JobPanel],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <a routerLink="/app/chat" class="small">← {{ t('chat_back') }}</a>
      <h1>{{ t('chat_title') }}</h1>
      <app-job-panel [applicationId]="applicationId()" />
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <section class="sheet thread" #thread aria-live="polite" [attr.aria-label]="t('chat_title')">
        @if (loaded() && messages().length === 0) { <p class="muted">{{ t('chat_empty') }}</p> }
        @for (m of messages(); track m.id) {
          <div class="bubble" [class.mine]="m.mine">
            <p>{{ m.body }}</p>
            <span class="small muted">{{ time(m.createdAt) }}</span>
          </div>
        }
      </section>
      <form class="composer row" (submit)="send($event)">
        <label class="sr-only" for="body">{{ t('chat_write') }}</label>
        <textarea id="body" class="input" rows="2" [maxLength]="max" [placeholder]="t('chat_write')"
                  [value]="draft()" (input)="draft.set($any($event.target).value)"
                  (keydown.enter)="enter($event)"></textarea>
        <button type="submit" class="btn btn-primary" [disabled]="!draft().trim() || sending()">{{ t('chat_send') }}</button>
      </form>
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 14px; }
    .thread { display: grid; gap: 10px; max-height: 60vh; overflow-y: auto; align-content: start; min-height: 240px; }
    .bubble { max-width: 80%; padding: 8px 12px; border-radius: 12px; background: var(--bg, #f4f6fb); justify-self: start; }
    .bubble.mine { justify-self: end; background: var(--blue, #2f6bff); color: #fff; }
    .bubble.mine .muted { color: #dbe4ff; }
    .bubble p { margin: 0 0 4px; white-space: pre-wrap; overflow-wrap: anywhere; }
    .composer { align-items: flex-end; }
    .composer textarea { flex: 1; resize: vertical; }
  `,
})
export class ChatPage implements OnInit {
  /** The route parameter, bound as an input. */
  readonly applicationId = input.required<string>();

  private readonly api = inject(ChatApi);
  private readonly i18n = inject(I18n);
  private readonly threadEl = viewChild<ElementRef<HTMLElement>>('thread');
  protected readonly t = this.i18n.t;
  protected readonly max = MAX_BODY;
  protected readonly messages = signal<ChatMessage[]>([]);
  protected readonly loaded = signal(false);
  protected readonly error = signal('');
  protected readonly draft = signal('');
  protected readonly sending = signal(false);
  private timer: ReturnType<typeof setTimeout> | undefined;
  private stopped = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.stopped = true;
      clearTimeout(this.timer);
    });
  }

  async ngOnInit(): Promise<void> {
    await this.refresh();
    this.loaded.set(true);
    this.schedule();
  }

  /** Enter sends, Shift+Enter makes a new line. */
  protected enter(event: Event): void {
    if ((event as KeyboardEvent).shiftKey) return;
    void this.send(event);
  }

  protected async send(event: Event): Promise<void> {
    event.preventDefault();
    const body = this.draft().trim();
    if (!body || this.sending()) return;
    this.sending.set(true);
    this.error.set('');
    try {
      const sent = await firstValueFrom(this.api.send(this.applicationId(), body));
      this.draft.set('');
      this.append([sent]);
    } catch (e) {
      const code = problemOf(e).errors?.[0]?.code;
      this.error.set(this.i18n.has(`chat_err_${code}`) ? this.t(`chat_err_${code}` as never) : describe(e, this.i18n).message);
    } finally {
      this.sending.set(false);
    }
  }

  protected time(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang() === 'ar' ? 'ar-TN-u-nu-latn' : this.i18n.lang(),
      { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }).format(new Date(iso));
  }

  private async refresh(): Promise<void> {
    const last = this.messages().at(-1)?.createdAt;
    try {
      const news = await firstValueFrom(this.api.messages(this.applicationId(), last));
      if (news.length) {
        this.append(news);
        if (news.some((m) => !m.mine)) await firstValueFrom(this.api.markRead(this.applicationId())).catch(() => undefined);
      } else if (!this.loaded()) {
        await firstValueFrom(this.api.markRead(this.applicationId())).catch(() => undefined);
      }
      this.error.set('');
    } catch (e) {
      // a polling failure must not wipe the conversation: show it and keep trying
      this.error.set(describe(e, this.i18n).message);
    }
  }

  private append(news: ChatMessage[]): void {
    const known = new Set(this.messages().map((m) => m.id));
    const fresh = news.filter((m) => !known.has(m.id));
    if (!fresh.length) return;
    this.messages.update((list) => [...list, ...fresh]);
    queueMicrotask(() => setTimeout(() => {
      const el = this.threadEl()?.nativeElement;
      if (el) el.scrollTop = el.scrollHeight;
    }));
  }

  private schedule(): void {
    if (this.stopped) return;
    const wait = typeof document !== 'undefined' && document.hidden ? POLL_HIDDEN_MS : POLL_VISIBLE_MS;
    this.timer = setTimeout(async () => {
      await this.refresh();
      this.schedule();
    }, wait);
  }
}
