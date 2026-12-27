import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ChatConversation, ChatMessage } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { ChatList } from './chat-list';
import { ChatPage } from './chat-page';

const MSG = (id: string, mine: boolean, body: string, at = '2026-12-01T10:00:00Z'): ChatMessage =>
  ({ id, senderId: mine ? 'me' : 'other', mine, body, createdAt: at });

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

/** The job panel above the thread asks for the job once; these tests are about the thread. */
function dropJob(ctrl: HttpTestingController): void {
  ctrl.match((r) => r.url.endsWith('/job')).forEach((r) => r.flush({}, { status: 404, statusText: 'Not Found' }));
}

describe('chat screens', () => {
  let ctrl: HttpTestingController;
  const text = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? '';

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

  it('shows the thread on the right sides, marks it read, and sends a new message', async () => {
    const f = TestBed.createComponent(ChatPage);
    f.componentRef.setInput('applicationId', 'a1');
    f.detectChanges();
    dropJob(ctrl);
    ctrl.expectOne((r) => r.method === 'GET' && r.url === '/api/v1/applications/a1/messages' && !r.params.has('after'))
      .flush([MSG('m1', false, 'Welcome! Monday?')]);
    await settle(f);
    ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/applications/a1/messages/read').flush(null);
    await settle(f);

    const bubbles = (f.nativeElement as HTMLElement).querySelectorAll('.bubble');
    expect(bubbles.length).toBe(1);
    expect(bubbles[0].classList.contains('mine')).toBeFalse();
    expect(text(f)).toContain('Welcome! Monday?');

    const area = (f.nativeElement as HTMLElement).querySelector('textarea') as HTMLTextAreaElement;
    area.value = '  Monday works.  ';
    area.dispatchEvent(new Event('input'));
    f.detectChanges();
    (f.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit'));
    const post = ctrl.expectOne((r) => r.method === 'POST' && r.url === '/api/v1/applications/a1/messages');
    expect(post.request.body).toEqual({ body: 'Monday works.' });
    post.flush(MSG('m2', true, 'Monday works.', '2026-12-01T10:01:00Z'));
    await settle(f);

    expect((f.nativeElement as HTMLElement).querySelectorAll('.bubble').length).toBe(2);
    expect((f.nativeElement as HTMLElement).querySelectorAll('.bubble.mine').length).toBe(1);
    expect(area.value).toBe('');
    f.destroy();
  });

  it('an empty thread invites to say hello, and a send is impossible while the box is blank', async () => {
    const f = TestBed.createComponent(ChatPage);
    f.componentRef.setInput('applicationId', 'a1');
    f.detectChanges();
    dropJob(ctrl);
    ctrl.expectOne((r) => r.url === '/api/v1/applications/a1/messages').flush([]);
    await settle(f);
    ctrl.expectOne((r) => r.url === '/api/v1/applications/a1/messages/read').flush(null);
    await settle(f);

    expect(text(f)).toContain('No messages yet');
    expect(((f.nativeElement as HTMLElement).querySelector('button[type=submit]') as HTMLButtonElement).disabled).toBeTrue();
    f.destroy();
  });

  it('lists the conversations with what is unread', async () => {
    const f = TestBed.createComponent(ChatList);
    f.detectChanges();
    const list: ChatConversation[] = [
      { applicationId: 'a1', opportunityTitle: 'Logo for a café', otherName: 'Café El Medina', lastBody: 'See you', unread: 2 },
    ];
    ctrl.expectOne('/api/v1/applications/conversations').flush(list);
    await settle(f);

    expect(text(f)).toContain('Café El Medina');
    expect(text(f)).toContain('2 unread');
    expect((f.nativeElement as HTMLElement).querySelector('li a')?.getAttribute('href')).toBe('/app/chat/a1');
  });
});
