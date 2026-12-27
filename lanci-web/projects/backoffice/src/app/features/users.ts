import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { AdminUserPage } from '../core/models';
import { messageOf } from '../core/problem';
import { Pager, dateOnly, stateClass, words } from './parts';

const ROLES = ['STUDENT', 'BUSINESS', 'REVIEWER', 'SUPPORT', 'ADMIN', 'SUPER_ADMIN'];
const STATUSES = ['ACTIVE', 'PENDING_EMAIL', 'LOCKED', 'SUSPENDED'];

/** BO-03: find a person by name or email, filter by role and status. */
@Component({
  selector: 'bo-users',
  imports: [RouterLink, Pager],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">People</span><h1>Users</h1></header>
    <div class="pg-body">
      <div class="pg-bar">
        <label class="field"><span>Search</span>
          <input class="input" type="search" placeholder="Name or email" [value]="query()" (input)="type($any($event.target).value)" /></label>
        <label class="field"><span>Role</span>
          <select class="input" [value]="role()" (change)="pick('role', $any($event.target).value)">
            <option value="">All roles</option>
            @for (r of roles; track r) { <option [value]="r">{{ words(r) }}</option> }
          </select></label>
        <label class="field"><span>Status</span>
          <select class="input" [value]="status()" (change)="pick('status', $any($event.target).value)">
            <option value="">All statuses</option>
            @for (s of statuses; track s) { <option [value]="s">{{ words(s) }}</option> }
          </select></label>
      </div>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="sheet pg-table">
        <table>
          <thead><tr><th>Person</th><th>Email</th><th>Role</th><th>Status</th><th>Joined</th><th></th></tr></thead>
          <tbody>
            @for (u of page()?.items ?? []; track u.id) {
              <tr>
                <td><strong>{{ u.name }}</strong></td>
                <td>{{ u.email }}</td>
                <td>{{ roleText(u.roles) }}</td>
                <td><span class="tag" [class]="'tag ' + state(u.status)">{{ words(u.status) }}</span></td>
                <td>{{ date(u.createdAt) }}</td>
                <td><a class="btn" [routerLink]="['/admin/users', u.id]">Open</a></td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="empty">{{ loading() ? 'Loading…' : 'Nobody matches these filters.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      <bo-pager [page]="pageNumber()" [size]="page()?.size ?? 20" [total]="page()?.total ?? 0" (go)="goTo($event)" />
    </div>
  `,
})
export class Users implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly roles = ROLES;
  protected readonly statuses = STATUSES;
  protected readonly query = signal('');
  protected readonly role = signal('');
  protected readonly status = signal('');
  protected readonly pageNumber = signal(0);
  protected readonly page = signal<AdminUserPage | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  protected readonly words = words;
  protected readonly date = dateOnly;
  protected readonly state = stateClass;
  private typing: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.typing));
  }

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected type(value: string): void {
    this.query.set(value);
    clearTimeout(this.typing);
    this.typing = setTimeout(() => { this.pageNumber.set(0); void this.load(); }, 300);
  }

  protected pick(field: 'role' | 'status', value: string): Promise<void> {
    (field === 'role' ? this.role : this.status).set(value);
    this.pageNumber.set(0);
    return this.load();
  }

  protected goTo(page: number): Promise<void> {
    this.pageNumber.set(page);
    return this.load();
  }

  protected roleText(roles: string[]): string {
    return roles.map(words).join(', ');
  }

  private async load(): Promise<void> {
    try {
      this.page.set(await firstValueFrom(this.api.users(this.query(), this.role(), this.status(), this.pageNumber())));
      this.error.set('');
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }
}
