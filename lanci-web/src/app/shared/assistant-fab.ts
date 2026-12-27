import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { filter } from 'rxjs';
import { AuthStore } from '../core/auth/auth-store';
import { I18n } from '../core/i18n/i18n';
import { AssistantStore } from '../features/assistant/assistant-store';
import { ChatPanel } from '../features/assistant/chat-panel';

/**
 * The AI assistant as a floating chat button on every screen, for the accounts that may use it. It opens a small
 * chat window; the full page (conversations, the brief helper) stays one click away. Hidden on that page itself.
 */
@Component({
  selector: 'app-assistant-fab',
  imports: [ChatPanel, RouterLink],
  providers: [AssistantStore],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (visible()) {
      @if (open()) {
        <section class="popup" id="ai-popup" role="dialog" [attr.aria-label]="t('ai_title')">
          <header class="head">
            <strong>{{ t('ai_title') }}</strong>
            <a class="full" routerLink="/app/assistant" (click)="open.set(false)">{{ t('ai_fab_full') }}</a>
            <button type="button" class="x" id="ai-close" [attr.aria-label]="t('ai_fab_close')" (click)="toggle()">×</button>
          </header>
          <div class="chat"><app-chat-panel /></div>
        </section>
      }
      <button type="button" class="fab" id="ai-fab" [attr.aria-expanded]="open()" [attr.aria-label]="t(open() ? 'ai_fab_close' : 'ai_fab_open')"
              (click)="toggle()">
        @if (open()) {
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
        } @else {
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" aria-hidden="true"><path d="M4 5h16v11H9l-5 4z" /><path d="M9 10h6M9 13h3" stroke-linecap="round" /></svg>
        }
      </button>
    }
  `,
  styles: `
    .fab { position: fixed; inset-block-end: 24px; inset-inline-end: 24px; z-index: 900; width: 56px; height: 56px;
      border-radius: 50%; border: 0; background: var(--blue); color: #fff; cursor: pointer; display: grid; place-items: center;
      box-shadow: 0 6px 20px rgba(11, 16, 48, 0.3); }
    .fab:hover { background: var(--blue-dark); }
    .fab:focus-visible { outline: 3px solid var(--ink); outline-offset: 3px; }
    .popup { position: fixed; inset-block-end: 92px; inset-inline-end: 24px; z-index: 900; width: min(400px, calc(100vw - 32px));
      max-height: min(640px, calc(100vh - 120px)); display: flex; flex-direction: column; background: #fff;
      border: 1px solid var(--rule); border-top: 2px solid var(--ink); box-shadow: 0 12px 40px rgba(11, 16, 48, 0.28); }
    .head { display: flex; align-items: center; gap: 12px; padding: 12px 16px; border-bottom: 1px solid var(--rule); }
    .full { margin-inline-start: auto; font-size: 13px; }
    .x { border: 0; background: none; font-size: 24px; line-height: 1; cursor: pointer; color: var(--muted); padding: 0 4px; }
    .chat { overflow-y: auto; padding: 12px; }
    @media (max-width: 520px) { .fab { inset-block-end: 16px; inset-inline-end: 16px; } .popup { inset-inline-end: 16px; inset-block-end: 84px; } }
  `,
})
export class AssistantFab {
  private readonly auth = inject(AuthStore);
  private readonly store = inject(AssistantStore);
  private readonly router = inject(Router);
  protected readonly t = inject(I18n).t;

  protected readonly open = signal(false);
  private readonly path = signal(this.router.url);
  private started = false;

  protected readonly visible = computed(
    () => this.auth.signedIn() && (this.auth.can('ai:chat:use') || this.auth.can('ai:brief:use'))
      && !this.path().startsWith('/app/assistant'));

  constructor() {
    const sub = this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe((e) => {
      this.path.set((e as NavigationEnd).urlAfterRedirects);
    });
    inject(DestroyRef).onDestroy(() => sub.unsubscribe());
  }

  protected async toggle(): Promise<void> {
    this.open.update((v) => !v);
    if (this.open() && !this.started) {
      this.started = true; // load the conversations the first time only
      await this.store.init(this.auth.can('ai:chat:use') ? 'student_help' : 'business_brief');
    }
  }
}
