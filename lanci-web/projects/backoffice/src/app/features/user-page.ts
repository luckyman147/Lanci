import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { AdminUserDetail, AuditEntry } from '../core/models';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';
import { ReasonForm, dateOnly, dateTime, stateClass, words } from './parts';

/** BO-03: one person's account state, with suspend and reactivate (a reason is required and logged). */
@Component({
  selector: 'bo-user-page',
  imports: [RouterLink, ReasonForm],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><a routerLink="/admin/users" class="small">← Users</a><h1>{{ user()?.displayName ?? 'User' }}</h1></header>
    <div class="pg-body">
      @if (done()) { <div class="alert ok" role="status">{{ done() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (user(); as u) {
        <div class="pg-two">
          <section class="sheet stack"><h2>Account</h2>
            <dl class="pg-dl">
              <dt>Name</dt><dd>{{ u.firstName }} {{ u.lastName }}</dd>
              <dt>Email</dt><dd>{{ u.email }}</dd>
              <dt>Role</dt><dd>{{ roleText(u) }}</dd>
              <dt>Status</dt><dd><span class="tag" [class]="'tag ' + state(u.status)">{{ words(u.status) }}</span></dd>
              <dt>Language</dt><dd>{{ u.locale.toUpperCase() }}</dd>
              <dt>Joined</dt><dd>{{ date(u.createdAt) }}</dd>
              <dt>Email confirmed</dt><dd>{{ u.emailVerifiedAt ? date(u.emailVerifiedAt) : 'Not yet' }}</dd>
              <dt>Last sign-in</dt><dd>{{ time(u.lastSignInAt) }}</dd>
              @if (u.verification) { <dt>Student verification</dt><dd>{{ words(u.verification) }}</dd> }
            </dl>
            <p class="small">Passwords and identity documents are never shown here.</p>
          </section>

          @if (session.can('user:suspend')) {
            <section class="sheet stack"><h2>{{ u.status === 'SUSPENDED' ? 'Reactivate this account' : 'Suspend this account' }}</h2>
              @if (u.status === 'SUSPENDED') {
                <p class="muted">The person can sign in again. Their opportunities come back if they are a business.</p>
              } @else {
                <p class="muted">The person is signed out at once and cannot sign in. A business disappears from the public list.
                  They get an email.</p>
              }
              @if (!asking()) {
                <div><button type="button" class="btn" [class.btn-danger]="u.status !== 'SUSPENDED'" [class.btn-primary]="u.status === 'SUSPENDED'"
                             (click)="asking.set(true)">{{ u.status === 'SUSPENDED' ? 'Reactivate…' : 'Suspend…' }}</button></div>
              } @else {
                <bo-reason-form [label]="u.status === 'SUSPENDED' ? 'Why is it reactivated?' : 'Why is it suspended?'"
                                [action]="u.status === 'SUSPENDED' ? 'Reactivate account' : 'Suspend account'"
                                [danger]="u.status !== 'SUSPENDED'" [busy]="busy()" tells="the person is emailed"
                                (confirmed)="change(u, $event)" (cancelled)="asking.set(false)" />
              }
            </section>
          }
        </div>

        @if (session.can('audit:read')) {
          <section class="sheet stack"><h2>Recent activity on this account</h2>
            @for (e of history(); track e.id) {
              <p><strong>{{ words(e.action) }}</strong> <span class="small">by {{ e.actorName ?? 'the system' }} · {{ time(e.at) }}</span>
                @if (e.reason) { <br /><span class="muted">{{ e.reason }}</span> }</p>
            } @empty { <p class="muted">Nothing yet.</p> }
          </section>
        }
      } @else if (!error()) {
        <div class="sheet"><span class="spinner" role="status"></span></div>
      }
    </div>
  `,
})
export class UserPage implements OnInit {
  readonly id = input.required<string>();

  private readonly api = inject(AdminApi);
  protected readonly session = inject(Session);
  protected readonly user = signal<AdminUserDetail | null>(null);
  protected readonly history = signal<AuditEntry[]>([]);
  protected readonly asking = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly done = signal('');
  protected readonly words = words;
  protected readonly date = dateOnly;
  protected readonly time = dateTime;
  protected readonly state = stateClass;

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected roleText(u: AdminUserDetail): string {
    return u.roles.map(words).join(', ');
  }

  protected async change(u: AdminUserDetail, reason: string): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const suspended = u.status === 'SUSPENDED';
      await firstValueFrom(suspended ? this.api.reactivate(u.id, reason) : this.api.suspend(u.id, reason));
      this.done.set(suspended ? 'The account is active again. The person was emailed.' : 'The account is suspended. The person was emailed.');
      this.asking.set(false);
      await this.load();
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      this.user.set(await firstValueFrom(this.api.user(this.id())));
      if (this.session.can('audit:read')) {
        const page = await firstValueFrom(this.api.audit({ target: this.id() }, 10)).catch(() => null);
        this.history.set(page?.items ?? []);
      }
    } catch (e) {
      this.error.set(messageOf(e));
    }
  }
}
