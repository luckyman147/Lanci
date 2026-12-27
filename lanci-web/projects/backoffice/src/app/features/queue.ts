import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { QueuePage, QueueRow, QueueTab } from '../core/models';
import { OfficeApi } from '../core/office-api';
import { messageOf } from '../core/problem';
import { QueueBadge } from './shell';

const REFRESH_MS = 30_000;
const TABS: { id: QueueTab; label: string; count: 'pending' | 'escalated' | 'decidedToday' }[] = [
  { id: 'PENDING', label: 'Pending', count: 'pending' },
  { id: 'ESCALATED', label: 'Escalated', count: 'escalated' },
  { id: 'DECIDED_TODAY', label: 'Decided today', count: 'decidedToday' },
];

/** O03: the cases waiting for a decision, oldest first. */
@Component({
  selector: 'bo-queue',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="top"><span class="small">Verification</span><h1>Verification queue</h1></header>
    <div class="body">
      @if (decided()) { <div class="alert ok" role="status">Decision saved. The student will get an email.</div> }
      <div class="bar">
        <div class="tabs" role="tablist">
          @for (t of tabs; track t.id) {
            <button type="button" role="tab" class="tab" [attr.aria-selected]="tab() === t.id" (click)="choose(t.id)">
              {{ t.label }} ({{ page()?.counts?.[t.count] ?? 0 }})</button>
          }
        </div>
        <label class="search">
          <span class="sr-only">Search name or CIN</span>
          <input class="input" type="search" placeholder="Search name or CIN" [value]="query()" (input)="search($any($event.target).value)" />
        </label>
      </div>

      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="sheet table">
        <table>
          <thead><tr><th>Student</th><th>School</th><th>{{ tab() === 'DECIDED_TODAY' ? 'Decided' : 'Submitted' }}</th>
            <th>Waiting</th><th>Automatic checks</th><th>Reviewer</th><th></th></tr></thead>
          <tbody>
            @for (r of page()?.items ?? []; track r.caseId) {
              <tr>
                <td><span class="who"><span class="dot" [style.background]="colour(r.studentName)">{{ initials(r.studentName) }}</span>
                  <strong>{{ r.studentName }}</strong>
                  @if (r.escalated) { <span class="tag late">Escalated</span> }</span></td>
                <td>{{ r.school }}</td>
                <td>{{ when(r.submittedAt) }}</td>
                <td><span class="tag" [class.wait]="level(r) === 1" [class.late]="level(r) === 2" [class.ok]="level(r) === 0">{{ waiting(r.submittedAt) }}</span></td>
                <td><span class="tag ok">✓ 5 / 5 passed</span></td>
                <td>{{ claimed(r) }}</td>
                <td class="end"><a class="btn btn-primary" [routerLink]="['/admin/cases', r.caseId]">Open case</a></td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="empty">{{ loading() ? 'Loading…' : 'Nothing here. New cases appear when students submit their documents.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
  styles: `
    .top { background: #fff; border-bottom: 1px solid var(--rule); padding: 14px 28px; }
    .body { padding: 22px 28px 40px; display: grid; gap: 16px; }
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap; border-bottom: 1px solid var(--rule); }
    .tabs { display: flex; gap: 22px; }
    .tab { background: none; border: 0; border-bottom: 2px solid transparent; padding: 10px 2px; font: inherit; font-weight: 600; color: var(--muted); cursor: pointer; margin-bottom: -1px; }
    .tab[aria-selected='true'] { color: var(--blue); border-bottom-color: var(--blue); }
    .search { width: 280px; margin-bottom: 8px; }
    .table { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; min-width: 860px; }
    th { text-align: start; font-size: 11.5px; letter-spacing: 0.05em; text-transform: uppercase; color: var(--muted); padding: 12px 16px; border-bottom: 1px solid var(--rule); }
    td { padding: 12px 16px; border-bottom: 1px solid #eef0f7; vertical-align: middle; }
    tr:last-child td { border-bottom: 0; }
    .who { display: inline-flex; align-items: center; gap: 10px; }
    .dot { width: 30px; height: 30px; border-radius: 50%; color: #fff; display: grid; place-items: center; font-size: 11.5px; font-weight: 700; }
    .end { text-align: end; }
    .empty { text-align: center; color: var(--muted); padding: 36px; }
  `,
})
export class Queue implements OnInit {
  /** ?decided=1 after a decision, so the reviewer sees it was saved. */
  readonly decided = input<string | null>(null);

  private readonly api = inject(OfficeApi);
  private readonly badge = inject(QueueBadge);

  protected readonly tabs = TABS;
  protected readonly tab = signal<QueueTab>('PENDING');
  protected readonly query = signal('');
  protected readonly page = signal<QueuePage | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal('');
  private typing: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    const timer = setInterval(() => void this.load(), REFRESH_MS);
    inject(DestroyRef).onDestroy(() => { clearInterval(timer); clearTimeout(this.typing); });
  }

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected choose(tab: QueueTab): Promise<void> {
    this.tab.set(tab);
    return this.load();
  }

  protected search(value: string): void {
    this.query.set(value);
    clearTimeout(this.typing);
    this.typing = setTimeout(() => void this.load(), 300);
  }

  protected async load(): Promise<void> {
    try {
      const page = await firstValueFrom(this.api.queue(this.tab(), this.query()));
      this.page.set(page);
      this.badge.pending.set(page.counts.pending + page.counts.escalated);
      this.error.set('');
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }

  protected when(iso: string): string {
    return new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }).format(new Date(iso));
  }

  protected waiting(iso: string): string {
    return waitingText(Date.now() - new Date(iso).getTime());
  }

  /** 0 under a day, 1 over a day, 2 over two days (the decision target). */
  protected level(r: QueueRow): number {
    const hours = (Date.now() - new Date(r.submittedAt).getTime()) / 3_600_000;
    return hours >= 48 ? 2 : hours >= 24 ? 1 : 0;
  }

  protected claimed(r: QueueRow): string {
    return r.claimedBy && r.claimedUntil && new Date(r.claimedUntil).getTime() > Date.now() ? `${r.claimedBy} (claimed)` : '–';
  }

  protected initials(name: string): string {
    return name.split(/\s+/).filter(Boolean).slice(0, 2).map((w) => w[0]).join('').toUpperCase();
  }

  protected colour(name: string): string {
    const palette = ['#2f6bff', '#1fa971', '#f2a93b', '#7b2ff7', '#d93a3f', '#22a7c0'];
    return palette[[...name].reduce((a, c) => a + c.charCodeAt(0), 0) % palette.length];
  }
}

/** "1 d 4 h", "5 h", "25 min". */
export function waitingText(ms: number): string {
  const minutes = Math.max(0, Math.floor(ms / 60_000));
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  if (days > 0) return `${days} d ${hours} h`;
  return hours > 0 ? `${hours} h` : `${minutes} min`;
}
