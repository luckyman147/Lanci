import { AbstractControl, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';

/** Same rules as the server, so the screen and the platform agree (the platform checks again). */
export const MIN_PASSWORD = 10;
export const TERMS_VERSION = '2026-12';

export const emailRule: ValidatorFn = Validators.pattern(/^[^\s@]+@[^\s@]+\.[^\s@]+$/);
export const passwordRules: ValidatorFn[] = [Validators.required, Validators.minLength(MIN_PASSWORD)];

export const mustBeTrue: ValidatorFn = (c: AbstractControl): ValidationErrors | null =>
  c.value === true ? null : { required: true };

/** The first problem of a control as a translation key, or null when it is fine. */
export function errorKey(control: AbstractControl): 'err_required' | 'err_email' | 'err_password_short' | null {
  if (control.valid) {
    return null;
  }
  if (control.hasError('required')) {
    return 'err_required';
  }
  if (control.hasError('minlength')) {
    return 'err_password_short';
  }
  return 'err_email';
}

/** Only follow return addresses inside this app: no other site, no protocol tricks. */
export function safeReturnUrl(value: string | null): string {
  return value && value.startsWith('/') && !value.startsWith('//') && !value.includes('\\')
    ? value
    : '/app/account';
}
