import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';

/** Heights (percent) of a bar series: the largest value fills the chart, zero stays a thin line. */
export function barHeights(values: number[]): number[] {
  const max = Math.max(1, ...values);
  return values.map((v) => Math.round((v / max) * 100));
}

/** "18 Dec, 21:05". */
export function dateTime(iso?: string | null): string {
  return iso ? new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' })
    .format(new Date(iso)) : '–';
}

/** "18 Dec 2026". */
export function dateOnly(iso?: string | null): string {
  return iso ? new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }).format(new Date(iso)) : '–';
}

/** "SUPER_ADMIN" -> "Super admin". */
export function words(code: string): string {
  const text = code.toLowerCase().replace(/_/g, ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** The tag colour of an account or moderation state. */
export function stateClass(state: string): string {
  if (['ACTIVE', 'VISIBLE', 'APPROVED'].includes(state)) return 'ok';
  if (['SUSPENDED', 'REMOVED', 'LOCKED'].includes(state)) return 'late';
  return 'wait';
}

/** Previous and next page of a list that has a total. */
@Component({
  selector: 'bo-pager',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (total() > 0) {
      <div class="pg-pager">
        <span>{{ from() }}–{{ to() }} of {{ total() }}</span>
        <span class="row">
          <button type="button" class="btn" [disabled]="page() === 0" (click)="go.emit(page() - 1)">Previous</button>
          <button type="button" class="btn" [disabled]="to() >= total()" (click)="go.emit(page() + 1)">Next</button>
        </span>
      </div>
    }
  `,
})
export class Pager {
  readonly page = input.required<number>();
  readonly size = input.required<number>();
  readonly total = input.required<number>();
  readonly go = output<number>();

  protected from(): number {
    return this.page() * this.size() + 1;
  }

  protected to(): number {
    return Math.min(this.total(), (this.page() + 1) * this.size());
  }
}

/** Asks for the reason of a sensitive action; nothing is sent until a reason of a few words is written. */
@Component({
  selector: 'bo-reason-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <form class="sheet stack" (submit)="submit($event)">
      <div class="field">
        <label [for]="id">{{ label() }}</label>
        <textarea [id]="id" class="input" rows="3" maxlength="500" [value]="text()"
                  (input)="text.set($any($event.target).value)"></textarea>
        <span class="small">The reason is kept in the activity log{{ tells() ? ' and ' + tells() : '' }}.</span>
      </div>
      <div class="row">
        <button type="submit" class="btn" [class.btn-danger]="danger()" [class.btn-primary]="!danger()"
                [disabled]="busy() || text().trim().length < 3">{{ action() }}</button>
        <button type="button" class="btn" (click)="cancelled.emit()">Cancel</button>
      </div>
    </form>
  `,
})
export class ReasonForm {
  readonly label = input('Reason');
  readonly action = input.required<string>();
  readonly danger = input(false);
  readonly busy = input(false);
  /** Who else reads the reason, for example "sent to the business". */
  readonly tells = input('');
  readonly confirmed = output<string>();
  readonly cancelled = output<void>();
  protected readonly text = signal('');
  protected readonly id = 'reason-' + Math.random().toString(36).slice(2, 8);

  protected submit(event: Event): void {
    event.preventDefault();
    const reason = this.text().trim();
    if (reason.length >= 3) this.confirmed.emit(reason);
  }
}
