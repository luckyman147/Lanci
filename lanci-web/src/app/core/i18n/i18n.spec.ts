import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ar } from './ar';
import { en } from './en';
import { fr } from './fr';
import { I18n } from './i18n';

describe('I18n', () => {
  let i18n: I18n;

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] });
    i18n = TestBed.inject(I18n);
  });

  afterEach(() => {
    localStorage.removeItem('lanci.lang');
    document.documentElement.dir = 'ltr';
  });

  it('has the same keys in French, English and Arabic and no empty text', () => {
    const keys = Object.keys(fr).sort();
    expect(Object.keys(en).sort()).toEqual(keys);
    expect(Object.keys(ar).sort()).toEqual(keys);
    for (const dictionary of [fr, en, ar]) {
      expect(Object.values(dictionary).every((text) => text.trim().length > 0)).toBeTrue();
    }
  });

  it('keeps the same placeholders in every language', () => {
    const placeholders = (text: string) => (text.match(/\{\w+\}/g) ?? []).sort();
    for (const key of Object.keys(fr) as (keyof typeof fr)[]) {
      expect(placeholders(en[key])).withContext(key).toEqual(placeholders(fr[key]));
      expect(placeholders(ar[key])).withContext(key).toEqual(placeholders(fr[key]));
    }
  });

  it('replaces placeholders', () => {
    i18n.set('en');
    expect(i18n.t('check_body', { email: 'a@b.tn' })).toContain('a@b.tn');
  });

  it('mirrors the page for Arabic and remembers the choice', () => {
    i18n.set('ar');
    expect(document.documentElement.dir).toBe('rtl');
    expect(document.documentElement.lang).toBe('ar');
    expect(localStorage.getItem('lanci.lang')).toBe('ar');
    i18n.set('fr');
    expect(document.documentElement.dir).toBe('ltr');
  });
});
