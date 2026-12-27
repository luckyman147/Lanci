import { provideZonelessChangeDetection } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { I18n } from '../../core/i18n/i18n';
import { NotFound } from './not-found';

describe('not found page', () => {
  it('says the page is missing and offers two ways out', () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([])] });
    TestBed.inject(I18n).set('en');
    const f = TestBed.createComponent(NotFound);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.querySelector('h1')?.textContent).toContain('Page not found');
    expect([...el.querySelectorAll('a')].map((a) => a.getAttribute('href'))).toEqual(['/', '/opportunities']);
  });
});
