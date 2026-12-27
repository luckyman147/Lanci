import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { CompanyCase, CompanyDocKind, CompanyOfficeApi, CompanyQueue, CompanyRejectReason } from '../core/company-api';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';

const REASONS: { code: CompanyRejectReason; label: string }[] = [
  { code: 'UNREADABLE', label: 'Unreadable document' },
  { code: 'EXPIRED_DOCUMENT', label: 'Document too old' },
  { code: 'NAME_MISMATCH', label: 'Names do not match' },
  { code: 'MISSING_DOCUMENT', label: 'Missing document' },
  { code: 'NOT_REGISTERED', label: 'Company not found in the registry' },
  { code: 'SUSPECTED_FRAUD', label: 'Document not valid' },
  { code: 'OTHER', label: 'Other' },
];
const DOC_LABEL: Record<CompanyDocKind, string> = {
  REGISTRY_EXTRACT: 'Registry extract or certificate of existence',
  REPRESENTATIVE_ID: 'ID of the legal representative',
};

/** The companies waiting for verification: the list, and the chosen case with its documents and the decision. */
@Component({
  selector: 'bo-companies',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="top"><span class="small">Verification</span><h1>Company verification</h1></header>
    <div class="body">
      @if (done()) { <div class="alert ok" role="status" id="co-done">{{ done() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="tabs" role="tablist">
        <button type="button" role="tab" class="tab" id="tab-pending" [attr.aria-selected]="tab() === 'PENDING'" (click)="choose('PENDING')">
          Pending ({{ queue()?.pending ?? 0 }})</button>
        <button type="button" role="tab" class="tab" id="tab-decided" [attr.aria-selected]="tab() === 'DECIDED_TODAY'" (click)="choose('DECIDED_TODAY')">
          Decided today ({{ queue()?.decidedToday ?? 0 }})</button>
      </div>

      <div class="sheet table">
        <table>
          <thead><tr><th>Company</th><th>Tax number</th><th>Submitted</th><th></th></tr></thead>
          <tbody>
            @for (r of queue()?.rows ?? []; track r.id) {
              <tr [class.chosen]="chosen()?.id === r.id">
                <td><strong>{{ r.legalName }}</strong></td>
                <td>{{ r.taxId }}</td>
                <td>{{ when(r.submittedAt) }}</td>
                <td class="end"><button type="button" class="btn btn-primary" [id]="'open-' + r.id" (click)="open(r.id)">Open case</button></td>
              </tr>
            } @empty {
              <tr><td colspan="4" class="empty">{{ loading() ? 'Loading…' : 'Nothing here. New cases appear when companies submit their documents.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>

      @if (chosen(); as c) {
        <section class="sheet stack" id="co-case">
          <h2>{{ c.details.legalName }}</h2>
          <dl class="facts">
            <dt>Tax number</dt><dd>{{ c.details.taxId }}</dd>
            <dt>Registry number</dt><dd>{{ c.details.registryNumber }}</dd>
            <dt>Legal representative</dt><dd>{{ c.details.representativeName }}</dd>
            <dt>Account email</dt><dd>{{ c.ownerEmail }}</dd>
            <dt>Attempt</dt><dd>{{ c.attempt }}</dd>
          </dl>
          <h3>Documents</h3>
          @for (d of c.documents; track d.kind) {
            <div class="row doc">
              <span>{{ docLabel(d.kind) }} <span class="small">{{ d.fileName }}</span></span>
              <button type="button" class="btn" [id]="'doc-' + d.kind" (click)="view(c.id, d.kind)" [disabled]="busy()">View</button>
            </div>
          } @empty { <p class="muted">The documents were deleted 30 days after the decision.</p> }

          @if (c.status === 'PENDING') {
            <div class="decide">
              <button type="button" class="btn btn-ok" id="co-approve" (click)="approve(c.id)" [disabled]="busy() || !session.can('verification:decide')">✓ Approve</button>
              <div class="field">
                <label for="co-reason">Or reject with a reason</label>
                <select id="co-reason" class="input" [ngModel]="reason()" (ngModelChange)="reason.set($event)">
                  @for (r of reasons; track r.code) { <option [value]="r.code">{{ r.label }}</option> }
                </select>
              </div>
              <textarea id="co-note" class="input" placeholder="Note for the business (optional)" maxlength="500"
                        [ngModel]="note()" (ngModelChange)="note.set($event)"></textarea>
              <button type="button" class="btn btn-danger" id="co-reject" (click)="reject(c.id)" [disabled]="busy() || !session.can('verification:decide')">Reject and tell the business</button>
            </div>
          } @else {
            <p class="muted" id="co-decided">This case is {{ c.status.toLowerCase() }}.</p>
          }
        </section>
      }
    </div>
  `,
  styles: `
    .top { background: #fff; border-bottom: 1px solid var(--rule); padding: 14px 28px; }
    .body { padding: 22px 28px 40px; display: grid; gap: 16px; }
    .tabs { display: flex; gap: 22px; border-bottom: 1px solid var(--rule); }
    .tab { background: none; border: 0; border-bottom: 2px solid transparent; padding: 10px 2px; font: inherit; font-weight: 600; color: var(--muted); cursor: pointer; margin-bottom: -1px; }
    .tab[aria-selected='true'] { color: var(--blue); border-bottom-color: var(--blue); }
    .table { padding: 0; overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; min-width: 640px; }
    th { text-align: start; font-size: 11.5px; letter-spacing: 0.05em; text-transform: uppercase; color: var(--muted); padding: 12px 16px; border-bottom: 1px solid var(--rule); }
    td { padding: 12px 16px; border-bottom: 1px solid #eef0f7; vertical-align: middle; }
    tr.chosen td { background: #f3f7ff; }
    .end { text-align: end; }
    .empty { text-align: center; color: var(--muted); padding: 36px; }
    .facts { display: grid; grid-template-columns: 180px 1fr; gap: 6px 16px; margin: 0; }
    .facts dt { color: var(--muted); }
    .facts dd { margin: 0; font-weight: 500; }
    .doc { justify-content: space-between; padding: 8px 0; border-bottom: 1px solid var(--rule); }
    .decide { display: grid; gap: 10px; max-width: 460px; padding-top: 8px; }
  `,
})
export class Companies implements OnInit {
  private readonly api = inject(CompanyOfficeApi);
  protected readonly session = inject(Session);

  protected readonly reasons = REASONS;
  protected readonly tab = signal<'PENDING' | 'DECIDED_TODAY'>('PENDING');
  protected readonly queue = signal<CompanyQueue | null>(null);
  protected readonly chosen = signal<CompanyCase | null>(null);
  protected readonly loading = signal(true);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly done = signal('');
  protected readonly reason = signal<CompanyRejectReason>('UNREADABLE');
  protected readonly note = signal('');
  private readonly urls: string[] = [];

  constructor() {
    inject(DestroyRef).onDestroy(() => this.urls.forEach((u) => URL.revokeObjectURL(u)));
  }

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected choose(tab: 'PENDING' | 'DECIDED_TODAY'): Promise<void> {
    this.tab.set(tab);
    this.chosen.set(null);
    return this.load();
  }

  protected docLabel(kind: CompanyDocKind): string {
    return DOC_LABEL[kind];
  }

  protected when(iso: string): string {
    return new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }).format(new Date(iso));
  }

  protected async open(id: string): Promise<void> {
    this.error.set('');
    this.done.set('');
    this.note.set('');
    try {
      this.chosen.set(await firstValueFrom(this.api.detail(id)));
    } catch (e) {
      this.error.set(messageOf(e));
    }
  }

  /** Opens the decrypted document in a new tab; the server writes who opened it. */
  protected async view(id: string, kind: CompanyDocKind): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      const file = await firstValueFrom(this.api.document(id, kind));
      const url = URL.createObjectURL(file);
      this.urls.push(url);
      window.open(url, '_blank', 'noopener');
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }

  protected approve(id: string): Promise<void> {
    return this.decide(() => this.api.approve(id), 'Approved. The business is told by email and in the app.');
  }

  protected reject(id: string): Promise<void> {
    return this.decide(() => this.api.reject(id, this.reason(), this.note()), 'Rejected. The business is told the reason.');
  }

  private async decide(call: () => import('rxjs').Observable<void>, message: string): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(call());
      this.chosen.set(null);
      this.done.set(message);
      await this.load();
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    this.loading.set(true);
    try {
      this.queue.set(await firstValueFrom(this.api.queue(this.tab())));
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }
}
