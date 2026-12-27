import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { I18n } from '../../../core/i18n/i18n';

/** Four facts in one line of plain text, under the 3D stage. The little triangle between them is the logo's own shape. */
@Component({
  selector: 'app-ticker',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul class="ticker">
      <li>{{ t('tk1') }}</li>
      <li>{{ t('tk2') }}</li>
      <li>{{ t('tk3') }}</li>
      <li>{{ t('tk4') }}</li>
    </ul>
  `,
  styles: `
    .ticker { list-style: none; margin: 0; padding: 20px 24px; display: flex; flex-wrap: wrap; justify-content: center; gap: 8px 14px;
      background: #0b1030; border-top: 1px solid rgba(255, 255, 255, 0.1); color: #aab3d6; font-size: 14px; }
    li + li::before { content: ''; display: inline-block; margin-inline-end: 14px; vertical-align: 1px; border-inline: 4px solid transparent;
      border-bottom: 7px solid #2f6bff; }
    @media (max-width: 640px) { .ticker { flex-direction: column; align-items: center; } li + li::before { display: none; } }
  `,
})
export class Ticker {
  protected readonly t = inject(I18n).t;
}
