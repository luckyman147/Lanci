import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { I18n } from '../core/i18n/i18n';

/** A progress bar for a file that is being sent: its name and how much of it has left. Shows nothing when idle. */
@Component({
  selector: 'app-upload-progress',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (value() !== null) {
      <div class="up" role="status">
        <div class="line">
          <span class="name">{{ t('up_sending', { name: name() }) }}</span>
          <span class="pct">{{ value() }}%</span>
        </div>
        <progress max="100" [value]="value()" [attr.aria-label]="t('up_sending', { name: name() })"></progress>
      </div>
    }
  `,
  styles: `
    .up { display: grid; gap: 6px; }
    .line { display: flex; justify-content: space-between; gap: 12px; font-size: 13px; }
    .name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .pct { font-variant-numeric: tabular-nums; font-weight: 600; }
    progress { width: 100%; height: 8px; accent-color: var(--blue); }
  `,
})
export class UploadProgress {
  /** 0 to 100 while a file is being sent, null otherwise. */
  readonly value = input<number | null>(null);
  readonly name = input('');
  protected readonly t = inject(I18n).t;
}
