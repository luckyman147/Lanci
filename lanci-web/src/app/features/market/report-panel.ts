import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { describe, problemOf } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

export const REPORT_REASONS = ['SPAM', 'MISLEADING', 'UNSAFE', 'DISCRIMINATION', 'OTHER'] as const;

/** "Report this opportunity": a reason and a few words; the staff decide, and the reporter stays anonymous. */
@Component({
  selector: 'app-report-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (sent()) {
      <p class="small muted" role="status">{{ t('report_sent') }}</p>
    } @else if (!open()) {
      <button type="button" class="link" (click)="open.set(true)">{{ t('report_link') }}</button>
    } @else {
      <form class="sheet stack" (submit)="send($event)" aria-labelledby="report-title">
        <h3 id="report-title">{{ t('report_title') }}</h3>
        <p class="muted small">{{ t('report_lead') }}</p>
        <div class="field">
          <label for="report-reason">{{ t('report_reason') }}</label>
          <select id="report-reason" class="input" (change)="reason.set($any($event.target).value)">
            @for (r of reasons; track r) { <option [value]="r" [selected]="reason() === r">{{ t(reasonKey(r)) }}</option> }
          </select>
        </div>
        <div class="field">
          <label for="report-details">{{ t('report_details') }}</label>
          <textarea id="report-details" class="input" rows="3" maxlength="500" [value]="details()"
                    (input)="details.set($any($event.target).value)"></textarea>
        </div>
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        <div class="row">
          <button type="submit" class="btn btn-primary" [disabled]="busy()">{{ t('report_send') }}</button>
          <button type="button" class="btn" (click)="open.set(false)">{{ t('report_cancel') }}</button>
        </div>
      </form>
    }
  `,
  styles: `
    .link { background: none; border: 0; padding: 0; font: inherit; color: var(--muted); text-decoration: underline; cursor: pointer; }
  `,
})
export class ReportPanel {
  readonly opportunityId = input.required<string>();

  private readonly api = inject(MarketApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly reasons = REPORT_REASONS;
  protected readonly open = signal(false);
  protected readonly sent = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly reason = signal<string>('SPAM');
  protected readonly details = signal('');

  protected reasonKey(reason: string): keyof Dictionary {
    return `report_reason_${reason}` as keyof Dictionary;
  }

  protected async send(event: Event): Promise<void> {
    event.preventDefault();
    this.error.set('');
    this.busy.set(true);
    try {
      await firstValueFrom(this.api.report(this.opportunityId(), this.reason(), this.details().trim()));
      this.sent.set(true);
    } catch (e) {
      const key = `report_err_${problemOf(e).errors?.[0]?.code ?? problemOf(e).code}`;
      this.error.set(this.i18n.has(key) ? this.t(key as keyof Dictionary) : describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
