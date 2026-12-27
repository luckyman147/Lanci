import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { I18n } from '../../core/i18n/i18n';

/** The three steps of verification. The content is a real sequence, so the numbers carry meaning. */
@Component({
  selector: 'app-verification-steps',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ol class="steps" [attr.aria-label]="t('ver_title')">
      @for (label of labels; track label; let i = $index) {
        <li [class.done]="i + 1 < current()" [class.now]="i + 1 === current()"
            [attr.aria-current]="i + 1 === current() ? 'step' : null">
          <span class="n" aria-hidden="true">{{ i + 1 < current() ? '✓' : i + 1 }}</span>
          <span class="label">{{ t(label) }}</span>
        </li>
      }
    </ol>
  `,
  styles: `
    .steps { list-style: none; margin: 0; padding: 0; display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
    li { display: flex; align-items: center; gap: 8px; color: var(--muted); font-weight: 600; font-size: 13px; }
    li + li::before { content: ''; width: 28px; border-top: 1px solid var(--rule); margin-inline-end: 4px; }
    .n { width: 26px; height: 26px; border-radius: 50%; display: grid; place-items: center; font-size: 12.5px;
      background: var(--sheet); border: 1px solid var(--rule); }
    .now { color: var(--ink); }
    .now .n { background: var(--blue); border-color: var(--blue); color: #fff; }
    .done .n { background: var(--green); border-color: var(--green); color: #fff; }
  `,
})
export class VerificationSteps {
  /** 1 = details, 2 = documents, 3 = review */
  readonly current = input.required<number>();
  protected readonly t = inject(I18n).t;
  protected readonly labels = ['ver_step_details', 'ver_step_docs', 'ver_step_review'] as const;
}
