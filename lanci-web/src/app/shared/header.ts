import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../core/auth/auth-service';
import { AuthStore } from '../core/auth/auth-store';
import { I18n, Lang } from '../core/i18n/i18n';
import { Dictionary } from '../core/i18n/fr';
import { ChatUnread } from '../features/chat/chat-unread';
import { NotificationBell } from '../features/inbox/notification-bell';
import { Avatar } from './avatar';
import { Logo } from './logo';

const STUDENT_LINKS: { path: string; label: keyof Dictionary }[] = [
  { path: '/opportunities', label: 'menu_opportunities' },
  { path: '/app/applications', label: 'menu_applications' },
  { path: '/app/portfolio', label: 'menu_portfolio' },
  { path: '/app/chat', label: 'menu_messages' },
];
const BUSINESS_LINKS: { path: string; label: keyof Dictionary }[] = [
  { path: '/app/company', label: 'menu_company' },
  { path: '/app/opportunities', label: 'menu_my_opportunities' },
  { path: '/app/chat', label: 'menu_messages' },
];
const STAFF_LINKS: { path: string; label: keyof Dictionary }[] = [
  { path: '/admin/dashboard', label: 'menu_admin' },
];
/** Not built yet: shown greyed so people see what is coming. */
const STUDENT_SOON: (keyof Dictionary)[] = [];
const BUSINESS_SOON: (keyof Dictionary)[] = [];

/** The navy bar of every page: public links when signed out, the user's menu when signed in. */
@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive, Logo, Avatar, NotificationBell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="bar">
      <a routerLink="/" class="brand" aria-label="LANCI"><app-logo /></a>
      <nav class="links">
        @if (!store.signedIn()) {
          <a routerLink="/" fragment="how">{{ t('nav_how') }}</a>
          <a routerLink="/sign-up" [queryParams]="{ role: 'STUDENT' }">{{ t('nav_students') }}</a>
          <a routerLink="/sign-up" [queryParams]="{ role: 'BUSINESS' }">{{ t('nav_businesses') }}</a>
        } @else {
          @for (link of links(); track link.path) {
            <a [routerLink]="link.path" routerLinkActive="active">{{ t(link.label) }}
              @if (link.path === '/app/chat' && unread.count() > 0) {
                <span class="badge" [attr.aria-label]="t('chat_unread', { n: unread.count() })">{{ unread.count() }}</span>
              }
            </a>
          }
          @for (item of soon(); track item) {
            <span class="soon" [attr.title]="t('soon')">{{ t(item) }}</span>
          }
        }
      </nav>
      <div class="end">
        <label class="lang">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
            <circle cx="12" cy="12" r="9" /><path d="M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18" />
          </svg>
          <span class="sr-only">{{ t('language') }}</span>
          <select [value]="i18n.lang()" (change)="setLang($event)">
            <option value="fr">FR</option><option value="en">EN</option><option value="ar">AR</option>
          </select>
        </label>
        @if (store.signedIn()) {
          <app-notification-bell />
          <a class="user" routerLink="/app/account" routerLinkActive="active">
            <span>{{ store.user()?.profile?.displayName }}</span>
            <app-avatar [url]="store.user()?.profile?.avatarUrl" [initials]="store.initials()" [size]="32" />
          </a>
          <button type="button" class="btn nav-btn" (click)="signOut()">{{ t('sign_out') }}</button>
        } @else {
          <a routerLink="/sign-in" class="btn nav-btn">{{ t('sign_in') }}</a>
          <a routerLink="/sign-up" class="btn btn-primary nav-cta">{{ t('create_account') }}</a>
        }
      </div>
    </header>
  `,
  styles: `
    .bar { background: var(--navy); color: #fff; display: flex; align-items: center; gap: 32px;
      padding: 0 32px; min-height: 54px; }
    .links { display: flex; gap: 24px; flex: 1; }
    .links a, .soon { color: #cbd2ea; font-weight: 500; font-size: 13.5px; }
    .links a:hover, .links a.active { color: #fff; text-decoration: none; }
    .links a.active { border-bottom: 2px solid var(--blue); }
    .soon { cursor: default; opacity: 0.7; }
    .badge { display: inline-block; min-width: 18px; padding: 0 5px; margin-inline-start: 4px; border-radius: 9px;
      background: var(--blue); color: #fff; font-size: 11px; font-weight: 700; text-align: center; }
    .end { display: flex; align-items: center; gap: 12px; }
    .lang { display: inline-flex; align-items: center; gap: 6px; color: #cbd2ea; }
    .lang select { border-radius: var(--r-btn); background: transparent; color: #fff; border: 0; font: inherit; font-weight: 600; cursor: pointer; }
    .lang select option { color: #0b1030; }
    .nav-btn { background: transparent; color: #fff; border-color: #3a4272; padding: 7px 16px; font-size: 13px; white-space: nowrap; }
    .nav-btn:hover { border-color: #fff; }
    .nav-cta { padding: 7px 16px; font-size: 13px; }
    .user { display: inline-flex; align-items: center; gap: 10px; color: #fff; font-size: 13px; }
    .user:hover { text-decoration: none; }
    .avatar { width: 32px; height: 32px; border-radius: 50%; display: grid; place-items: center;
      background: var(--blue); font-weight: 700; font-size: 13px; }
    @media (max-width: 760px) { .links { display: none; } .bar { padding: 0 16px; gap: 12px; } }
    /* on a phone the three buttons do not fit: the home page and the sign-in page already offer "create account" */
    @media (max-width: 520px) { .nav-cta { display: none; } .end { gap: 8px; } }
  `,
})
export class Header {
  protected readonly store = inject(AuthStore);
  protected readonly unread = inject(ChatUnread);
  protected readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly business = computed(() => this.store.user()?.roles.includes('BUSINESS') ?? false);
  /** A team member (their session carries the authenticator step) works in the back office. */
  protected readonly staff = computed(() => this.store.user()?.mfa === true);
  protected readonly links = computed(() =>
    this.staff() ? STAFF_LINKS : this.business() ? BUSINESS_LINKS : STUDENT_LINKS);
  protected readonly soon = computed(() => (this.business() ? BUSINESS_SOON : STUDENT_SOON));

  protected setLang(event: Event): void {
    this.i18n.set((event.target as HTMLSelectElement).value as Lang);
  }

  protected async signOut(): Promise<void> {
    await this.auth.signOut();
    await this.router.navigateByUrl('/');
  }
}
