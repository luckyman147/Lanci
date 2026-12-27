import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { AssistantPage } from './assistant-page';

const AI = '/api/v1/ai';
const user = (role: 'STUDENT' | 'BUSINESS', permissions: string[]): UserView => ({ id: 'u', email: 'a@b.tn', roles: [role],
  permissions, status: 'ACTIVE', mfa: false, profile: { firstName: 'A', lastName: 'B', displayName: 'A B', locale: 'en' } });
const CONVERSATION = { id: 'c1', purpose: 'student_help', createdAt: '2026-12-11T10:00:00Z' };

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

describe('assistant', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const type = (f: ComponentFixture<unknown>, selector: string, value: string) => {
    const e = root(f).querySelector(selector) as HTMLInputElement;
    e.value = value;
    e.dispatchEvent(new Event('input'));
  };
  const submit = (f: ComponentFixture<unknown>) =>
    (root(f).querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));

  async function open(role: 'STUDENT' | 'BUSINESS', conversations: unknown[] = [], remaining = 30) {
    TestBed.inject(AuthStore).user.set(user(role, [role === 'STUDENT' ? 'ai:chat:use' : 'ai:brief:use']));
    const f = TestBed.createComponent(AssistantPage);
    f.detectChanges();
    await Promise.resolve();
    ctrl.expectOne(`${AI}/conversations`).flush(conversations);
    ctrl.expectOne(`${AI}/usage`).flush({ limit: 30, used: 30 - remaining, remaining });
    await settle(f);
    return f;
  }

  beforeEach(() => {
    localStorage.removeItem('lanci.lang');
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    ctrl = TestBed.inject(HttpTestingController);
    TestBed.inject(I18n).set('en');
  });

  afterEach(() => {
    ctrl.verify();
    localStorage.removeItem('lanci.lang');
  });

  it('starts a conversation on the first message, shows the answer, the notice and what is left of today', async () => {
    const f = await open('STUDENT');
    expect(root(f).textContent).toContain('30 messages left today.');
    expect(root(f).textContent).toContain('No conversation yet.');
    expect(root(f).querySelector('app-brief-helper')).toBeNull();

    type(f, 'textarea', 'Help me write to this business');
    submit(f);
    await Promise.resolve();
    ctrl.expectOne(`${AI}/conversations`).flush(CONVERSATION);
    await settle(f);
    const sent = ctrl.expectOne(`${AI}/conversations/c1/messages`);
    expect(sent.request.body).toEqual({ content: 'Help me write to this business', shareProfile: false });
    sent.flush({ text: 'Here is a draft.', promptVersion: 'student-help.v1', language: 'en', notice: 'AI answers can be wrong.', remaining: 29 });
    await settle(f);

    expect(root(f).textContent).toContain('Here is a draft.');
    expect(root(f).textContent).toContain('AI answers can be wrong.');
    expect(root(f).textContent).toContain('29 messages left today.');
    expect((root(f).querySelector('textarea') as HTMLTextAreaElement).value).toBe('');
    expect(root(f).querySelectorAll('app-conversation-list li').length).toBe(1);
  });

  it('shares my school only when I tick the box', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    (root(f).querySelector('input[type=checkbox]') as HTMLInputElement).click();
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .open')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush({ ...CONVERSATION, messages: [{ role: 'user', content: 'Earlier' }] });
    await settle(f);
    expect(root(f).textContent).toContain('Earlier');
    type(f, 'textarea', 'And now?');
    submit(f);
    const sent = ctrl.expectOne(`${AI}/conversations/c1/messages`);
    expect(sent.request.body.shareProfile).toBeTrue();
    sent.flush({ text: "ok", promptVersion: "v", language: "en", notice: "", remaining: 28 });
    await settle(f);
  });

  it('says why a message was refused and keeps it out of the conversation', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .open')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush({ ...CONVERSATION, messages: [] });
    await settle(f);
    type(f, 'textarea', 'my cin is 01234567');
    submit(f);
    ctrl.expectOne(`${AI}/conversations/c1/messages`)
      .flush({ code: 'MESSAGE_REFUSED', reason: 'CIN_DETECTED' }, { status: 422, statusText: 'x' });
    await settle(f);
    expect(root(f).querySelector('.alert.error')?.textContent).toContain('Never share your CIN number');
    expect(root(f).querySelectorAll('.msg').length).toBe(0);
    expect((root(f).querySelector('textarea') as HTMLTextAreaElement).value).toBe('my cin is 01234567');
  });

  it('explains the daily limit and a provider outage', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .open')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush({ ...CONVERSATION, messages: [] });
    await settle(f);
    for (const [body, status, expected] of [[{ code: 'DAILY_LIMIT_REACHED', limit: 30 }, 429, 'limit of 30 messages'],
      [{ code: 'MODEL_UNAVAILABLE' }, 503, 'not available right now']] as const) {
      type(f, 'textarea', 'Hello');
      submit(f);
      ctrl.expectOne(`${AI}/conversations/c1/messages`).flush(body, { status, statusText: 'x' });
      await settle(f);
      expect(root(f).querySelector('.alert.error')?.textContent).toContain(expected);
    }
  });

  it('deletes a conversation only after confirmation', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    spyOn(window, 'confirm').and.returnValues(false, true);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .del')!.click();
    ctrl.expectNone(`${AI}/conversations/c1`);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .del')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush(null);
    await settle(f);
    expect(root(f).textContent).toContain('No conversation yet.');
  });

  it('writes a brief with a budget range, and opens the posting form filled in', async () => {
    const navigate = spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
    const f = await open('BUSINESS');
    expect(root(f).querySelector('app-brief-helper')).not.toBeNull();
    type(f, '#idea', 'ab');
    submit(f);
    await settle(f);
    expect(root(f).textContent).toContain('Describe what you need in a few words.');

    type(f, '#idea', 'A logo for my cafe');
    (root(f).querySelector('#kind') as HTMLSelectElement).value = 'LOGO';
    (root(f).querySelector('#kind') as HTMLSelectElement).dispatchEvent(new Event('change'));
    type(f, '#city', 'Tunis');
    root(f).querySelector<HTMLFormElement>('app-brief-helper form')!.dispatchEvent(new Event('submit'));
    const request = ctrl.expectOne(`${AI}/briefs`);
    expect(request.request.body).toEqual({ idea: 'A logo for my cafe', type: 'LOGO', city: 'Tunis' });
    request.flush({ title: 'Logo for a cafe', description: 'We need a simple logo.', notice: 'AI answers can be wrong.',
      remaining: 29, budget: { min: 200, max: 300, currency: 'TND', basedOn: 4 } });
    await settle(f);
    expect(root(f).textContent).toContain('Suggested budget: 200 to 300 TND (from 4 similar opportunities on LANCI).');

    root(f).querySelector<HTMLButtonElement>('app-brief-helper article button')!.click();
    expect(navigate).toHaveBeenCalledWith('/app/opportunities/new', {
      state: { brief: { title: 'Logo for a cafe', description: 'We need a simple logo.', type: 'LOGO', city: 'Tunis',
        budgetMin: 200, budgetMax: 300 } } });
  });

  it('does not invent a budget when there are too few similar opportunities', async () => {
    const f = await open('BUSINESS');
    type(f, '#idea', 'A website');
    root(f).querySelector<HTMLFormElement>('app-brief-helper form')!.dispatchEvent(new Event('submit'));
    ctrl.expectOne(`${AI}/briefs`).flush({ title: 'Website', description: 'A site.', notice: '', remaining: 29, budget: null });
    await settle(f);
    expect(root(f).textContent).toContain('Not enough similar opportunities');
  });

  it('offers suggestions when the chat is empty, and a suggestion sends itself', async () => {
    const f = await open('STUDENT');
    const chips = root(f).querySelectorAll<HTMLButtonElement>('.chip');
    expect(chips.length).toBe(3);
    chips[0].click();
    await Promise.resolve();
    ctrl.expectOne(`${AI}/conversations`).flush(CONVERSATION);
    await settle(f);
    const sent = ctrl.expectOne(`${AI}/conversations/c1/messages`);
    expect(sent.request.body.content).toBe('Help me write an application message');
    sent.flush({ text: 'Done.', promptVersion: 'v', language: 'en', notice: '', remaining: 29 });
    await settle(f);
    expect(root(f).querySelectorAll('.chip').length).toBe(0);
  });

  it('sends with Enter but not with Shift+Enter, and starts over with New chat', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .open')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush({ ...CONVERSATION, messages: [{ role: 'user', content: 'Earlier' }] });
    await settle(f);
    type(f, 'textarea', 'Line one');
    const box = root(f).querySelector('textarea')!;
    box.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, cancelable: true }));
    ctrl.expectNone(`${AI}/conversations/c1/messages`);
    const enter = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    box.dispatchEvent(enter);
    expect(enter.defaultPrevented).toBeTrue();
    ctrl.expectOne(`${AI}/conversations/c1/messages`).flush({ text: 'Ok', promptVersion: 'v', language: 'en', notice: '', remaining: 29 });
    await settle(f);

    root(f).querySelector<HTMLButtonElement>('.bar .link')!.click();
    f.detectChanges();
    expect(root(f).querySelectorAll('.msg').length).toBe(0);
  });

  it('shows bold text and lists from the answer without trusting any markup', async () => {
    const f = await open('STUDENT', [CONVERSATION]);
    root(f).querySelector<HTMLButtonElement>('app-conversation-list .open')!.click();
    ctrl.expectOne(`${AI}/conversations/c1`).flush({ ...CONVERSATION, messages: [
      { role: 'assistant', content: 'Start with **your portfolio**.\n- link it\n- <img src=x onerror=alert(1)>' }] });
    await settle(f);
    const msg = root(f).querySelector('.msg')!;
    expect(msg.querySelector('strong')!.textContent).toBe('your portfolio');
    expect(msg.querySelectorAll('p.bullet').length).toBe(2);
    expect(msg.querySelector('img')).toBeNull();
    expect(msg.textContent).toContain('<img src=x onerror=alert(1)>');
  });
});
