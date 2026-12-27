import { ChangeDetectionStrategy, Component, Injectable, computed, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Session } from '../core/session';

/** The number on the sidebar badge; the queue page keeps it current. */
@Injectable({ providedIn: 'root' })
export class QueueBadge {
  readonly pending = signal(0);
}

/** The pages, each shown only to the roles that may open it (the server checks again on every call). */
const PAGES: { path: string; label: string; permission?: string }[] = [
  { path: '/admin/dashboard', label: 'Dashboard' },
  { path: '/admin/users', label: 'Users', permission: 'user:read' },
  { path: '/admin/reports', label: 'Reports', permission: 'opportunity:moderate' },
  { path: '/admin/ai-monitor', label: 'AI monitor', permission: 'audit:read' },
  { path: '/admin/activity-log', label: 'Activity log', permission: 'audit:read' },
  { path: '/admin/settings', label: 'Settings', permission: 'catalog:manage' },
];

/** The back office frame: navy sidebar and the page. */
@Component({
  selector: 'bo-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="frame">
      <aside class="side">
        <a routerLink="/admin/dashboard" class="brand" aria-label="LANCI Back office"><img src="logo.png" alt="LANCI" height="30" /></a>
        <nav aria-label="Back office">
          <p class="group">BACK OFFICE</p>
          <a routerLink="/admin/dashboard" routerLinkActive="active" class="item"><span>Dashboard</span></a>
          @if (session.can('verification:case:read')) {
            <a routerLink="/admin/queue" routerLinkActive="active" class="item">
              <span>Verification queue</span>
              @if (badge.pending() > 0) { <span class="count" [attr.aria-label]="badge.pending() + ' waiting'">{{ badge.pending() }}</span> }
            </a>
          }
          @if (session.can('verification:case:read')) {
            <a routerLink="/admin/companies" routerLinkActive="active" class="item"><span>Company verification</span></a>
          }
          @for (page of pages(); track page.path) {
            <a [routerLink]="page.path" routerLinkActive="active" class="item"><span>{{ page.label }}</span></a>
          }
        </nav>
        <div class="me">
          <span class="avatar" aria-hidden="true">{{ session.initials() }}</span>
          <span class="who"><strong>{{ session.user()?.profile?.displayName }}</strong>
            <span class="small">{{ role() }}</span></span>
          <button type="button" class="out" (click)="signOut()">Sign out</button>
        </div>
      </aside>
      <div class="main"><router-outlet /></div>
    </div>
  `,
  styles: `
    .frame { display: grid; grid-template-columns: 220px 1fr; min-height: 100vh; }
    .side { background: var(--navy); color: #cbd2ea; display: flex; flex-direction: column; padding: 18px 12px; gap: 18px; position: sticky; top: 0; height: 100vh; }
    .brand { padding: 4px 10px; }
    .group { font-size: 11px; letter-spacing: 0.08em; color: #7f88b3; padding: 0 10px; margin-bottom: 8px; }
    nav { display: grid; gap: 2px; flex: 1; align-content: start; }
    .item { display: flex; justify-content: space-between; align-items: center; padding: 9px 10px; border-radius: var(--r-btn);
      color: #cbd2ea; font-weight: 500; font-size: 14px; }
    a.item:hover { background: var(--navy-2); }
    .item.active { background: var(--navy-2); color: #fff; box-shadow: inset 3px 0 0 var(--blue); }
    .count { background: #ff5b5f; color: #fff; border-radius: 10px; padding: 0 8px; font-size: 12px; font-weight: 700; }
    .me { display: flex; align-items: center; gap: 10px; border-top: 1px solid #232a5c; padding-top: 14px; }
    .avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--blue); color: #fff; display: grid; place-items: center; font-weight: 700; font-size: 13px; flex: none; }
    .who { display: grid; line-height: 1.25; min-width: 0; color: #fff; flex: 1; }
    .who .small { color: #8e98c0; }
    .out { background: none; border: 0; color: #8e98c0; font: inherit; font-size: 12px; cursor: pointer; text-decoration: underline; }
    .main { min-width: 0; }
    @media (max-width: 800px) { .frame { grid-template-columns: 1fr; } .side { position: static; height: auto; } }
  `,
})
export class Shell {
  protected readonly session = inject(Session);
  protected readonly badge = inject(QueueBadge);
  private readonly router = inject(Router);
  /** The pages after the dashboard that this person may open. */
  protected readonly pages = computed(() =>
    PAGES.filter((p) => p.path !== '/admin/dashboard' && (!p.permission || this.session.can(p.permission))));

  protected role(): string {
    const roles = this.session.user()?.roles ?? [];
    return roles.length ? roles[0].charAt(0) + roles[0].slice(1).toLowerCase().replace('_', ' ') : '';
  }

  protected async signOut(): Promise<void> {
    await this.session.signOut();
    await this.router.navigateByUrl('/sign-in');
  }
}
