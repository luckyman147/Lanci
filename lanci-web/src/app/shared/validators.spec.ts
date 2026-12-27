import { FormControl, Validators } from '@angular/forms';
import { emailRule, errorKey, mustBeTrue, passwordRules, safeReturnUrl } from './validators';

describe('validators', () => {
  it('accepts only addresses with a domain and a dot', () => {
    const email = new FormControl('', [Validators.required, emailRule]);
    for (const bad of ['', 'x', 'a@b', 'a b@c.tn', '@c.tn']) {
      email.setValue(bad);
      expect(email.valid).withContext(bad).toBeFalse();
    }
    email.setValue('yosri@example.tn');
    expect(email.valid).toBeTrue();
  });

  it('needs 10 characters for a password, as the server does', () => {
    const password = new FormControl('123456789', passwordRules);
    expect(errorKey(password)).toBe('err_password_short');
    password.setValue('1234567890');
    expect(errorKey(password)).toBeNull();
    password.setValue('');
    expect(errorKey(password)).toBe('err_required');
  });

  it('requires the terms checkbox to be ticked', () => {
    expect(new FormControl(false, mustBeTrue).valid).toBeFalse();
    expect(new FormControl(true, mustBeTrue).valid).toBeTrue();
  });

  it('only follows return addresses inside the app', () => {
    expect(safeReturnUrl('/app/account')).toBe('/app/account');
    for (const evil of ['https://evil.example', '//evil.example', '/\\evil.example', 'javascript:alert(1)', '', null]) {
      expect(safeReturnUrl(evil)).withContext(String(evil)).toBe('/app/account');
    }
  });
});
