import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { CaseView } from '../core/models';
import { OfficeApi } from '../core/office-api';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';
import { DecisionPanel } from './decision-panel';
import { DocumentViewer } from './document-viewer';

const CHECK_LABELS: Record<string, string> = {
  CIN_FORMAT: 'CIN has 8 digits',
  CARD_VALID: 'Card not expired',
  NAME_MATCHES: 'Name matches account',
  PHOTOS_SHARP: 'Photos sharp and readable',
  CIN_UNIQUE: 'CIN not linked to another account',
};

/** O04: the documents next to what the student typed, and the decision. */
@Component({
  selector: 'bo-case',
  imports: [RouterLink, DocumentViewer, DecisionPanel],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="top">
      <span class="small"><a routerLink="/admin/queue">Verification queue</a> / Case #{{ id().slice(0, 8) }}</span>
      <h1>Case #{{ id().slice(0, 8) }}: {{ view()?.details?.fullName }}</h1>
    </header>

    @if (view(); as v) {
      <div class="body">
        <div class="left stack">
          @if (note()) { <div class="alert warn" role="status">{{ note() }}</div> }
          <div class="docs">
            <bo-document-viewer title="Student card" [caseId]="id()" [kinds]="card" [enabled]="holds()" />
            <bo-document-viewer title="CIN" [caseId]="id()" [kinds]="cin" [enabled]="holds()" />
          </div>
          @if (photoChecks(v); as lines) {
            @if (lines.length) {
              <section class="sheet stack" aria-labelledby="ocr-h">
                <h2 id="ocr-h">Photo check (automatic, a hint only)</h2>
                <ul class="checks">
                  @for (l of lines; track l.text) { <li [class.fail]="l.warn">{{ l.text }}</li> }
                </ul>
              </section>
            }
          }
          <section class="sheet stack">
            <h2>Form data (what the student typed)</h2>
            @if (v.details; as d) {
              <dl>
                <div><dt>Full name</dt><dd>{{ d.fullName }}</dd></div>
                <div><dt>CIN number</dt><dd>{{ d.cin }}</dd></div>
                <div><dt>Birth date</dt><dd>{{ date(d.birthDate) }}</dd></div>
                <div><dt>Phone</dt><dd>{{ d.phone }}</dd></div>
                <div><dt>School</dt><dd>{{ d.school }}</dd></div>
                <div><dt>Student number</dt><dd>{{ d.studentNumber }}</dd></div>
                <div><dt>Academic year</dt><dd>{{ d.academicYear }}</dd></div>
                <div><dt>Card expires</dt><dd>{{ date(d.cardExpiry) }}</dd></div>
              </dl>
            }
          </section>
        </div>

        <div class="right stack">
          <section class="sheet stack">
            <h2>Automatic checks</h2>
            <ul class="checks">
              @for (c of v.checks; track c.code) { <li [class.fail]="!c.passed">{{ c.passed ? '✓' : '✗' }} {{ label(c.code) }}</li> }
            </ul>
          </section>
          <bo-decision-panel [caseId]="id()" [enabled]="holds() && v.status === 'PENDING'" (decided)="done()" />
          <p class="small">{{ claimText() }}</p>
          @if (canClaimAgain()) { <button type="button" class="btn" (click)="claim()">Claim again</button> }
        </div>
      </div>
    } @else if (error()) {
      <div class="body"><div class="alert error" role="alert">{{ error() }} <a routerLink="/admin/queue">Back to the queue</a></div></div>
    } @else {
      <div class="body"><span class="spinner" role="status"></span></div>
    }
  `,
  styles: `
    .top { background: #fff; border-bottom: 1px solid var(--rule); padding: 12px 28px; display: grid; gap: 2px; }
    .body { padding: 22px 28px 40px; display: grid; grid-template-columns: 1fr 340px; gap: 20px; align-items: start; }
    .docs { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
    dl { margin: 0; display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px 20px; }
    dt { font-size: 12px; color: var(--muted); }
    dd { margin: 0; font-weight: 600; word-break: break-word; }
    .checks { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
    .checks li { color: #0e5c3b; font-weight: 500; }
    .checks li.fail { color: var(--red); }
    @media (max-width: 1100px) { .body { grid-template-columns: 1fr; } }
    @media (max-width: 720px) { .docs { grid-template-columns: 1fr; } dl { grid-template-columns: 1fr 1fr; } }
  `,
})
export class CasePage implements OnInit {
  /** The route parameter, bound as an input. */
  readonly id = input.required<string>();

  private readonly api = inject(OfficeApi);
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected readonly card = ['STUDENT_CARD' as const];
  protected readonly cin = ['CIN_FRONT' as const, 'CIN_BACK' as const];
  protected readonly view = signal<CaseView | null>(null);
  protected readonly error = signal('');
  protected readonly note = signal('');
  private readonly now = signal(Date.now());

  /** True while this reviewer holds an unexpired claim: the documents and the decision open. */
  protected readonly holds = computed(() => {
    const claim = this.view()?.claim;
    return !!claim && claim.reviewerId === this.session.user()?.id && new Date(claim.until).getTime() > this.now();
  });
  protected readonly claimText = computed(() => {
    const claim = this.view()?.claim;
    if (!claim || new Date(claim.until).getTime() <= this.now()) return 'Not claimed. Every action is saved in the activity log.';
    if (!this.holds()) return `Claimed by ${claim.reviewerName}.`;
    const minutes = Math.max(0, Math.ceil((new Date(claim.until).getTime() - this.now()) / 60_000));
    return `Case claimed by you for ${minutes} min. Every action is saved in the activity log.`;
  });
  protected readonly canClaimAgain = computed(() =>
    this.view()?.status === 'PENDING' && this.session.can('identity:document:open') && !this.holds() &&
    !(this.view()?.claim && new Date(this.view()!.claim!.until).getTime() > this.now()));

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  async ngOnInit(): Promise<void> {
    try {
      this.view.set(await firstValueFrom(this.api.detail(this.id())));
      if (this.view()?.status === 'PENDING' && this.session.can('identity:document:open')) {
        await this.claim();
      } else if (!this.session.can('identity:document:open')) {
        this.note.set('Your role can read the case but not open identity documents.');
      }
    } catch (e) {
      this.error.set(messageOf(e));
    }
  }

  protected async claim(): Promise<void> {
    try {
      this.view.set(await firstValueFrom(this.api.claim(this.id())));
      this.note.set('');
    } catch (e) {
      this.note.set(messageOf(e));
      this.view.set(await firstValueFrom(this.api.detail(this.id())));
    }
  }

  protected done(): void {
    void this.router.navigate(['/admin/queue'], { queryParams: { decided: 1 } });
  }

  /** One line per document that was read: what the automatic reading of the photo found on it. */
  protected photoChecks(v: CaseView): { text: string; warn: boolean }[] {
    const names: Record<string, string> = { STUDENT_CARD: 'Student card', CIN_FRONT: 'CIN front', CIN_BACK: 'CIN back' };
    return v.documents.filter((d) => d.ocr).map((d) => {
      const o = d.ocr!;
      if (o.status === 'NOT_READ') return { text: `${names[d.kind]}: could not be read automatically, check it by eye`, warn: true };
      const parts = [`name ${o.nameFound ? 'found' : 'NOT found'}`];
      if (o.cinFound !== undefined) parts.push(`CIN ${o.cinFound ? 'matches the form' : 'NOT found or different'}`);
      return { text: `${names[d.kind]}: ${parts.join(', ')}`, warn: o.nameFound === false || o.cinFound === false };
    });
  }

  protected label(code: string): string {
    return CHECK_LABELS[code] ?? code;
  }

  protected date(iso: string): string {
    return new Intl.DateTimeFormat('en-GB').format(new Date(iso));
  }
}
