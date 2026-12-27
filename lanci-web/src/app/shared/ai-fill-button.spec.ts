import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, provideZonelessChangeDetection, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { I18n } from '../core/i18n/i18n';
import { AiFillButton } from './ai-fill-button';

@Component({
  imports: [AiFillButton],
  template: `<app-ai-fill-button form="APPLICATION_MESSAGE" [facts]="facts" opportunityId="o1" (drafted)="out.set($event)" />`,
})
class Host {
  notes = '';
  readonly out = signal('');
  readonly facts = () => ({ notes: this.notes });
}

describe('write with AI button', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const press = async (f: ComponentFixture<Host>) => {
    root(f).querySelector<HTMLButtonElement>('button')!.click();
    await Promise.resolve();
  };

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting()] });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  it('asks for a few words first and sends nothing when the field is empty', async () => {
    const f = TestBed.createComponent(Host);
    f.detectChanges();
    await press(f);
    f.detectChanges();
    expect(root(f).textContent).toContain('Write a few words first');
  });

  it('sends what is typed, hands back the draft and reminds the person to read it', async () => {
    const f = TestBed.createComponent(Host);
    f.componentInstance.notes = 'I am a designer';
    f.detectChanges();
    await press(f);
    const req = ctrl.expectOne('/api/v1/ai/fill');
    expect(req.request.body).toEqual({ form: 'APPLICATION_MESSAGE', fields: { notes: 'I am a designer' }, opportunityId: 'o1' });
    req.flush({ text: 'Hello, I would love to help.', notice: 'AI answers can be wrong.', remaining: 2 });
    await f.whenStable();
    f.detectChanges();
    expect(f.componentInstance.out()).toBe('Hello, I would love to help.');
    expect(root(f).textContent).toContain('Read and edit this draft');
  });

  it('says why a draft could not be written', async () => {
    const f = TestBed.createComponent(Host);
    f.componentInstance.notes = 'my cin 01234567';
    f.detectChanges();
    await press(f);
    ctrl.expectOne('/api/v1/ai/fill').flush({ code: 'MESSAGE_REFUSED', reason: 'CIN_DETECTED' }, { status: 422, statusText: 'x' });
    await f.whenStable();
    f.detectChanges();
    expect(root(f).querySelector('[role=alert]')!.textContent).toContain('Never share your CIN number');
    expect(f.componentInstance.out()).toBe('');
  });
});
