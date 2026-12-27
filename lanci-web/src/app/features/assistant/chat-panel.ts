import { ChangeDetectionStrategy, Component, ElementRef, computed, effect, inject, input, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { AssistantStore } from './assistant-store';
import { I18n } from '../../core/i18n/i18n';

/** AI-01: the conversation and its message box. Sharing context (an opportunity, my school) is always my choice. */
@Component({
  selector: 'app-chat-panel',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet stack chat" aria-label="{{ t('ai_assistant') }}">
      @if (store.messages().length) {
        <div class="bar"><button type="button" class="link" (click)="store.startNew()">{{ t('ai_new_chat_btn') }}</button></div>
      }
      <div #log class="log" role="log" aria-live="polite">
        @for (m of store.messages(); track $index) {
          <div class="msg" [class.mine]="m.role === 'user'">
            <span class="who">{{ t(m.role === 'user' ? 'ai_you' : 'ai_assistant') }}</span>
            @for (line of lines(m.content); track $index) {
              <p [class.bullet]="line.bullet">@for (part of line.parts; track $index) {@if (part.bold) {<strong>{{ part.text }}</strong>} @else {{{ part.text }}}}</p>
            }
            @if (m.role !== 'user') {
              <button type="button" class="link copy" (click)="copy($index, m.content)">{{ t(copied() === $index ? 'ai_copied' : 'ai_copy') }}</button>
            }
          </div>
        } @empty {
          <p class="muted">{{ t(student() ? 'ai_empty_student' : 'ai_empty_business') }}</p>
          <div class="chips" role="group" [attr.aria-label]="t('ai_try')">
            @for (c of chips(); track c) {
              <button type="button" class="chip" [disabled]="store.busy()" (click)="ask(t(c))">{{ t(c) }}</button>
            }
          </div>
        }
        @if (store.busy()) { <p class="muted typing" role="status"><span class="dots" aria-hidden="true"></span>{{ t('ai_writing') }}</p> }
      </div>
      @if (store.notice()) { <p class="small">{{ store.notice() }}</p> }
      @if (store.error()) { <div class="alert error" role="alert">{{ store.error() }}</div> }
      @if (student()) {
        <label class="checkbox"><input type="checkbox" [checked]="share()" (change)="share.set(!share())" />{{ t('ai_share_profile') }}</label>
      }
      @if (opportunityTitle()) { <p class="small">{{ t('ai_about_opportunity', { title: opportunityTitle()! }) }}</p> }
      <form class="row send" (ngSubmit)="send()" [formGroup]="form" novalidate>
        <textarea class="input" rows="2" formControlName="text" maxlength="2000" (keydown.enter)="enter($event)"
                  [attr.aria-label]="t('ai_placeholder')" [placeholder]="t('ai_placeholder')"></textarea>
        <button class="btn btn-primary" type="submit" [disabled]="store.busy()">{{ t('ai_send') }}</button>
      </form>
      <p class="small">
        @if (store.remaining() !== null) { {{ t('ai_remaining', { n: store.remaining()! }) }} }
        {{ t('ai_enter_hint') }}
      </p>
    </section>
  `,
  styles: `
    .chat { gap: 12px; }
    .log { display: grid; gap: 12px; max-height: 52vh; overflow-y: auto; }
    .msg { background: #f4f6fb; border-radius: var(--r-field); padding: 10px 14px; max-width: 85%; }
    .msg.mine { background: #e8efff; margin-inline-start: auto; }
    .msg p { margin: 2px 0 0; white-space: pre-line; }
    .who { font-size: 12px; font-weight: 600; color: var(--muted); }
    .send { align-items: flex-end; flex-wrap: nowrap; }
    .bar { display: flex; justify-content: flex-end; }
    .link { background: none; border: 0; padding: 0; color: var(--blue-dark); font: inherit; font-size: 13px; cursor: pointer; text-decoration: underline; }
    .copy { margin-top: 6px; }
    .msg p.bullet { padding-inline-start: 14px; position: relative; }
    .msg p.bullet::before { content: '•'; position: absolute; inset-inline-start: 2px; }
    .chips { display: flex; flex-wrap: wrap; gap: 8px; }
    .chip { background: #fff; border: 1px solid var(--rule); border-radius: 999px; padding: 6px 12px; font: inherit; font-size: 13px; cursor: pointer; }
    .chip:hover:not(:disabled) { border-color: var(--blue); color: var(--blue-dark); }
    .dots::after { content: '…'; display: inline-block; animation: blink 1s steps(3, end) infinite; margin-inline-end: 4px; }
    @keyframes blink { 50% { opacity: 0.3; } }
    @media (prefers-reduced-motion: reduce) { .dots::after { animation: none; } }
    .send textarea { flex: 1; resize: vertical; }
  `,
})
export class ChatPanel {
  /** The opportunity being talked about (the user chose it), and its title for the reminder line. */
  readonly opportunityId = input<string | undefined>();
  readonly opportunityTitle = input<string | undefined>();

  protected readonly store = inject(AssistantStore);
  protected readonly t = inject(I18n).t;
  protected readonly share = signal(false);
  protected readonly student = computed(() => this.store.purpose() === 'student_help');
  protected readonly form = new FormGroup({ text: new FormControl('', { nonNullable: true }) });
  protected readonly copied = signal(-1);
  protected readonly chips = computed(() =>
    this.student() ? (['ai_chip_s1', 'ai_chip_s2', 'ai_chip_s3'] as const) : (['ai_chip_b1', 'ai_chip_b2', 'ai_chip_b3'] as const));
  private readonly log = viewChild<ElementRef<HTMLElement>>('log');

  constructor() {
    // the newest message (or the typing line) is always in view
    effect(() => {
      this.store.messages();
      this.store.busy();
      setTimeout(() => {
        const el = this.log()?.nativeElement;
        if (el) el.scrollTop = el.scrollHeight;
      });
    });
  }

  /** Enter sends; Shift+Enter (and an input method composing text) keep their usual meaning. */
  protected enter(event: Event): void {
    const e = event as KeyboardEvent;
    if (e.shiftKey || e.isComposing) return;
    e.preventDefault();
    void this.send();
  }

  protected async ask(text: string): Promise<void> {
    this.form.controls.text.setValue(text);
    await this.send();
  }

  protected async copy(index: number, text: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(text);
      this.copied.set(index);
      setTimeout(() => this.copied.set(-1), 1500);
    } catch {
      // no clipboard (insecure page, refused): the text can still be selected by hand
    }
  }

  /** Light formatting without innerHTML: "- item" lines and **bold** pieces, everything else is plain text. */
  protected lines(content: string): { bullet: boolean; parts: { text: string; bold: boolean }[] }[] {
    const marker = /^\s*[-*\u2022]\s+/;
    return content.split('\n').filter((l) => l.trim()).map((raw) => {
      const bullet = marker.test(raw);
      const text = bullet ? raw.replace(marker, '') : raw;
      return {
        bullet,
        parts: text.split(/(\*\*[^*]+\*\*)/).filter(Boolean).map((p) =>
          p.startsWith('**') && p.endsWith('**') && p.length > 4 ? { text: p.slice(2, -2), bold: true } : { text: p, bold: false }),
      };
    });
  }

  protected async send(): Promise<void> {
    const text = this.form.controls.text.value.trim();
    if (!text || this.store.busy()) return;
    const opportunityId = this.opportunityId();
    const context = this.student() ? { ...(opportunityId && { opportunityId }), shareProfile: this.share() } : {};
    if (await this.store.send(text, context)) this.form.reset();
  }
}
