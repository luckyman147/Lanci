import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { I18n } from '../core/i18n/i18n';

/** A password input with the eye button of the mockups. */
@Component({
  selector: 'app-password-field',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="wrap">
      <input class="input" [class.invalid]="invalid()" [id]="inputId()" [formControl]="control()"
             [type]="visible() ? 'text' : 'password'" [attr.autocomplete]="autocomplete()"
             [attr.aria-invalid]="invalid()" />
      <button type="button" class="eye" (click)="visible.set(!visible())"
              [attr.aria-label]="visible() ? t('hide_password') : t('show_password')">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
          <path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z" /><circle cx="12" cy="12" r="3" />
          @if (visible()) { <path d="M4 4l16 16" /> }
        </svg>
      </button>
    </div>
  `,
  styles: `
    .wrap { position: relative; }
    .input { padding-inline-end: 44px; }
    .eye { position: absolute; inset-block: 0; inset-inline-end: 6px; border: 0; background: none;
      color: var(--text); cursor: pointer; padding: 0 10px; }
  `,
})
export class PasswordField {
  readonly control = input.required<FormControl<string>>();
  readonly inputId = input.required<string>();
  readonly autocomplete = input('current-password');
  readonly invalid = input(false);
  protected readonly visible = signal(false);
  protected readonly t = inject(I18n).t;
}
