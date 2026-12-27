import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AiApi } from '../core/api/ai-api';
import { AiFillForm } from '../core/api/models';
import { describe } from '../core/api/problem';
import { I18n } from '../core/i18n/i18n';

/** "Write with AI" next to a text field: sends what the person already typed and hands back a draft to edit. */
@Component({
  selector: 'app-ai-fill-button',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="ai-fill">
      <button type="button" class="btn btn-quiet" [disabled]="busy()" (click)="run()">
        {{ t(busy() ? 'aif_busy' : 'aif_button') }}
      </button>
      @if (error()) { <span class="error-text" role="alert">{{ error() }}</span> }
      @else if (note()) { <span class="small" role="status">{{ t('aif_check') }} {{ note() }}</span> }
    </div>
  `,
  styles: `
    .ai-fill { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 6px; }
  `,
})
export class AiFillButton {
  readonly form = input.required<AiFillForm>();
  /** Read when the button is pressed, so it always sends what is in the form now. */
  readonly facts = input.required<() => Record<string, string>>();
  readonly opportunityId = input<string | undefined>();
  readonly drafted = output<string>();

  private readonly api = inject(AiApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly note = signal('');

  protected async run(): Promise<void> {
    const fields = this.facts()();
    if (!Object.values(fields).some((v) => v.trim())) return void this.error.set(this.t('aif_need'));
    this.busy.set(true);
    this.error.set('');
    this.note.set('');
    try {
      const reply = await firstValueFrom(this.api.fill(this.form(), fields, this.opportunityId()));
      this.drafted.emit(reply.text);
      this.note.set(reply.notice);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
