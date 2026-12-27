import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AiApi } from '../../core/api/ai-api';
import { AiConversation, AiMessage, AiPurpose } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

/** The state of one assistant page: my conversations, the open one, and what is left of today's messages. */
@Injectable()
export class AssistantStore {
  private readonly api = inject(AiApi);
  private readonly i18n = inject(I18n);

  readonly purpose = signal<AiPurpose>('student_help');
  readonly conversations = signal<AiConversation[]>([]);
  readonly currentId = signal<string | null>(null);
  readonly messages = signal<AiMessage[]>([]);
  readonly remaining = signal<number | null>(null);
  readonly notice = signal('');
  readonly busy = signal(false);
  readonly error = signal('');

  async init(purpose: AiPurpose): Promise<void> {
    this.purpose.set(purpose);
    await this.guard(async () => {
      const [list, usage] = await Promise.all([firstValueFrom(this.api.conversations()), firstValueFrom(this.api.usage())]);
      this.conversations.set(list.filter((c) => c.purpose === purpose));
      this.remaining.set(usage.remaining);
    });
  }

  startNew(): void {
    this.currentId.set(null);
    this.messages.set([]);
    this.notice.set('');
    this.error.set('');
  }

  async open(id: string): Promise<void> {
    await this.guard(async () => {
      const c = await firstValueFrom(this.api.messages(id));
      this.currentId.set(id);
      this.messages.set(c.messages);
      this.notice.set('');
    });
  }

  async remove(id: string): Promise<void> {
    await this.guard(async () => {
      await firstValueFrom(this.api.remove(id));
      this.conversations.update((list) => list.filter((c) => c.id !== id));
      if (this.currentId() === id) this.startNew();
    });
  }

  /** True when the answer arrived (the composer then clears its text). */
  async send(text: string, context: { opportunityId?: string; shareProfile?: boolean }): Promise<boolean> {
    this.busy.set(true);
    this.error.set('');
    this.messages.update((m) => [...m, { role: 'user', content: text }]);
    try {
      let id = this.currentId();
      if (!id) {
        const created = await firstValueFrom(this.api.create(this.purpose()));
        id = created.id;
        this.currentId.set(id);
        this.conversations.update((list) => [created, ...list]);
      }
      const reply = await firstValueFrom(this.api.send(id, text, context));
      this.messages.update((m) => [...m, { role: 'assistant', content: reply.text }]);
      this.remaining.set(reply.remaining);
      this.notice.set(reply.notice);
      return true;
    } catch (e) {
      this.messages.update((m) => m.slice(0, -1)); // the message was not answered: it is not in the history
      this.error.set(describe(e, this.i18n).message);
      return false;
    } finally {
      this.busy.set(false);
    }
  }

  private async guard(work: () => Promise<void>): Promise<void> {
    this.error.set('');
    try {
      await work();
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }
}
