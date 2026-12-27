import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { RejectReason } from '../core/models';
import { OfficeApi } from '../core/office-api';
import { messageOf } from '../core/problem';

const REASONS: { code: RejectReason; label: string }[] = [
  { code: 'UNREADABLE', label: 'Unreadable photo' },
  { code: 'EXPIRED_CARD', label: 'Card expired' },
  { code: 'NAME_MISMATCH', label: 'Name does not match' },
  { code: 'MISSING_DOCUMENT', label: 'Missing document' },
  { code: 'SUSPECTED_FRAUD', label: 'Document not valid' },
  { code: 'OTHER', label: 'Other' },
];

/** Approve, reject with a reason, or escalate for suspected fraud. Only the reviewer holding the case can act. */
@Component({
  selector: 'bo-decision-panel',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="decide stack">
      <h2>Your decision</h2>
      <button type="button" class="btn btn-ok btn-block" [disabled]="!enabled() || busy()" (click)="approve()">✓ Approve</button>
      <div class="field">
        <label for="reason">Or reject with a reason</label>
        <select id="reason" class="input" [ngModel]="reason()" (ngModelChange)="reason.set($event)" [disabled]="!enabled()">
          @for (r of reasons; track r.code) { <option [value]="r.code">{{ r.label }}</option> }
        </select>
      </div>
      <div class="field">
        <label for="note" class="sr-only">Note for the student</label>
        <textarea id="note" class="input" placeholder="Note for the student (optional)" [ngModel]="note()"
                  (ngModelChange)="note.set($event)" [disabled]="!enabled()" maxlength="500"></textarea>
      </div>
      <button type="button" class="btn btn-danger btn-block" [disabled]="!enabled() || busy()" (click)="reject()">Reject and tell the student</button>
      <button type="button" class="btn btn-block" [disabled]="!enabled() || busy()" (click)="escalate()">⚑ Escalate: suspected fraud</button>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
    </section>
  `,
  styles: `
    .decide { background: #fff; border: 2px solid var(--blue); border-radius: var(--r-sheet); padding: 18px; }
  `,
})
export class DecisionPanel {
  readonly caseId = input.required<string>();
  readonly enabled = input(false);
  readonly decided = output<void>();

  private readonly api = inject(OfficeApi);
  protected readonly reasons = REASONS;
  protected readonly reason = signal<RejectReason>('UNREADABLE');
  protected readonly note = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected approve(): Promise<void> {
    return this.run(() => firstValueFrom(this.api.approve(this.caseId())));
  }

  protected reject(): Promise<void> {
    return this.run(() => firstValueFrom(this.api.reject(this.caseId(), this.reason(), this.note().trim())));
  }

  protected escalate(): Promise<void> {
    return this.run(() => firstValueFrom(this.api.escalate(this.caseId(), this.note().trim())));
  }

  private async run(action: () => Promise<unknown>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await action();
      this.decided.emit();
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.busy.set(false);
    }
  }
}
