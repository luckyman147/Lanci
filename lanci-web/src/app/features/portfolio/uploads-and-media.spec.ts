import { HttpEventType } from '@angular/common/http';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { UserView } from '../../core/api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { AvatarPicker } from '../account/avatar-picker';
import { Header } from '../../shared/header';
import { CvPanel } from './cv-panel';
import { ProjectCard } from './project-card';
import { ProjectImages } from './project-images';
import { ProjectLinks } from './project-links';

const USER: UserView = {
  id: '1', email: 'a@b.tn', roles: ['STUDENT'], permissions: ['profile:own:update'], status: 'ACTIVE', mfa: false,
  profile: { firstName: 'Yosri', lastName: 'Ben Salah', displayName: 'Yosri B.', locale: 'en' },
};

/** Upload progress bars (CV, project images, profile picture) and the links and videos of a project. */
describe('uploads and project media', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const settle = async (f: ComponentFixture<unknown>) => {
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
  };
  const choose = (f: ComponentFixture<unknown>, selector: string, file: File) => {
    const input = root(f).querySelector(selector) as HTMLInputElement;
    const data = new DataTransfer();
    data.items.add(file);
    input.files = data.files;
    input.dispatchEvent(new Event('change'));
  };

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

  it('shows how much of the CV has been sent, then clears the bar', async () => {
    const f = TestBed.createComponent(CvPanel);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    await settle(f);
    expect(root(f).querySelector('progress')).toBeNull();

    choose(f, 'input[type=file]', new File(['%PDF-1.4'], 'my cv.pdf', { type: 'application/pdf' }));
    await settle(f);
    const upload = ctrl.expectOne('/api/v1/portfolio/cv');
    upload.event({ type: HttpEventType.UploadProgress, loaded: 40, total: 100 });
    await settle(f);
    expect((root(f).querySelector('progress') as HTMLProgressElement).value).toBe(40);
    expect(root(f).querySelector('.up')!.textContent).toContain('my cv.pdf');
    expect(root(f).querySelector('.up')!.textContent).toContain('40%');

    upload.flush({ present: true, fileName: 'my cv.pdf', sizeBytes: 8, uploadedAt: '2026-12-10T10:00:00Z' });
    await settle(f);
    expect(root(f).querySelector('progress')).toBeNull();
    expect(root(f).textContent).toContain('my cv.pdf');
  });

  it('previews the CV in a window over the page, with a link to open it in a new tab, and closes it', async () => {
    const f = TestBed.createComponent(CvPanel);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: true, fileName: 'my cv.pdf', sizeBytes: 8, uploadedAt: '2026-12-10T10:00:00Z' });
    await settle(f);
    expect(root(f).querySelector('#cv-viewer')).toBeNull();

    const revoke = spyOn(URL, 'revokeObjectURL').and.callThrough();
    (root(f).querySelector('#cv-preview') as HTMLElement).click();
    const request = ctrl.expectOne('/api/v1/portfolio/cv/file');
    expect(request.request.responseType).toBe('blob');
    request.flush(new Blob(['%PDF-1.4'], { type: 'application/pdf' }));
    await settle(f);

    expect(root(f).querySelector('#cv-viewer iframe')!.getAttribute('src')).toMatch(/^blob:/);
    expect(root(f).querySelector('#cv-viewer .file')!.textContent).toContain('my cv.pdf');
    expect(root(f).querySelector('#cv-newtab')!.getAttribute('target')).toBe('_blank');

    (root(f).querySelector('#cv-close') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('#cv-viewer')).toBeNull();
    expect(revoke).toHaveBeenCalled(); // the file is no longer held in memory
  });

  it('removes the bar when the CV upload fails', async () => {
    const f = TestBed.createComponent(CvPanel);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    await settle(f);

    choose(f, 'input[type=file]', new File(['%PDF-1.4'], 'my cv.pdf', { type: 'application/pdf' }));
    await settle(f);
    const upload = ctrl.expectOne('/api/v1/portfolio/cv');
    upload.event({ type: HttpEventType.UploadProgress, loaded: 10, total: 100 });
    upload.flush({}, { status: 500, statusText: 'Server Error' });
    await settle(f);

    expect(root(f).querySelector('progress')).toBeNull();
    expect(root(f).querySelector('.alert.error')).not.toBeNull();
  });

  it('shows the progress of each project image with its place among the chosen ones', async () => {
    const f = TestBed.createComponent(ProjectImages);
    f.componentRef.setInput('projectId', 'p1');
    f.detectChanges();
    const input = root(f).querySelector('input[type=file]') as HTMLInputElement;
    const data = new DataTransfer();
    data.items.add(new File([new Uint8Array(10)], 'a.png', { type: 'image/png' }));
    data.items.add(new File([new Uint8Array(10)], 'b.png', { type: 'image/png' }));
    input.files = data.files;
    input.dispatchEvent(new Event('change'));
    await settle(f);

    const first = ctrl.expectOne('/api/v1/portfolio/projects/p1/images');
    first.event({ type: HttpEventType.UploadProgress, loaded: 5, total: 10 });
    await settle(f);
    expect(root(f).querySelector('.up')!.textContent).toContain('a.png (1/2)');
    expect(root(f).querySelector('.up')!.textContent).toContain('50%');
    first.flush({ id: 'i1', url: '/api/v1/portfolio/images/i1' });
    await settle(f);

    const second = ctrl.expectOne('/api/v1/portfolio/projects/p1/images');
    second.event({ type: HttpEventType.UploadProgress, loaded: 10, total: 10 });
    await settle(f);
    expect(root(f).querySelector('.up')!.textContent).toContain('b.png (2/2)');
    second.flush({ id: 'i2', url: '/api/v1/portfolio/images/i2' });
    await settle(f);
    expect(root(f).querySelector('progress')).toBeNull();
    expect(root(f).querySelectorAll('.thumbs img').length).toBe(2);
  });

  it('adds a video and a link to a project and removes one', async () => {
    const f = TestBed.createComponent(ProjectLinks);
    f.componentRef.setInput('projectId', 'p1');
    f.detectChanges();
    const type = (selector: string, value: string) => {
      const e = root(f).querySelector(selector) as HTMLInputElement;
      e.value = value;
      e.dispatchEvent(new Event(e.tagName === 'SELECT' ? 'change' : 'input'));
    };

    type('#plk-kind', 'VIDEO');
    type('#plk-url', 'https://youtu.be/abc');
    root(f).querySelector('#plk-form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    const post = ctrl.expectOne('/api/v1/portfolio/projects/p1/links');
    expect(post.request.body).toEqual({ kind: 'VIDEO', url: 'https://youtu.be/abc' });
    post.flush({ id: 'l1', kind: 'VIDEO', url: 'https://youtu.be/abc' });
    await settle(f);
    expect(root(f).querySelector('#plk-list')!.textContent).toContain('Video');
    expect(root(f).querySelector('#plk-list a')!.getAttribute('target')).toBe('_blank');

    (root(f).querySelector('#plk-list button') as HTMLElement).click();
    ctrl.expectOne('/api/v1/portfolio/projects/p1/links/l1').flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    expect(root(f).querySelector('#plk-list')).toBeNull();
  });

  it('shows the error next to the address of a project link, and refuses an empty one', async () => {
    const f = TestBed.createComponent(ProjectLinks);
    f.componentRef.setInput('projectId', 'p1');
    f.detectChanges();

    root(f).querySelector('#plk-form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    await settle(f);
    ctrl.expectNone('/api/v1/portfolio/projects/p1/links');
    expect(root(f).querySelector('.error-text')).not.toBeNull();

    const e = root(f).querySelector('#plk-url') as HTMLInputElement;
    e.value = 'javascript:alert(1)';
    e.dispatchEvent(new Event('input'));
    root(f).querySelector('#plk-form')!.dispatchEvent(new Event('submit', { cancelable: true }));
    ctrl.expectOne('/api/v1/portfolio/projects/p1/links').flush(
      { code: 'VALIDATION_FAILED', errors: [{ field: 'url', code: 'LINK_FORMAT', message: 'x' }] },
      { status: 422, statusText: 'Unprocessable Entity' });
    await settle(f);
    expect(root(f).querySelector('.error-text')!.textContent).toContain('https://');
  });

  it('shows the links and videos on the project card', () => {
    const f = TestBed.createComponent(ProjectCard);
    f.componentRef.setInput('project', {
      id: 'p1', title: 'T', description: 'D', tags: [], visible: true, images: [], createdAt: '2026-12-01T10:00:00Z',
      links: [{ id: 'l1', kind: 'VIDEO', url: 'https://youtu.be/a' }, { id: 'l2', kind: 'LINK', url: 'https://behance.net/x' }],
    });
    f.detectChanges();
    const anchors = Array.from(root(f).querySelectorAll('.media a'));
    expect(anchors.map((a) => a.getAttribute('href'))).toEqual(['https://youtu.be/a', 'https://behance.net/x']);
    expect(anchors[0].textContent).toContain('Video');
    expect(anchors[0].getAttribute('rel')).toContain('noopener');
  });

  describe('profile picture', () => {
    /** A real small PNG, made by the browser. */
    async function png(): Promise<File> {
      const canvas = document.createElement('canvas');
      canvas.width = 400;
      canvas.height = 300;
      canvas.getContext('2d')!.fillRect(0, 0, 400, 300);
      const blob = await new Promise<Blob>((resolve) => canvas.toBlob((b) => resolve(b!), 'image/png'));
      return new File([blob], 'me.png', { type: 'image/png' });
    }

    /** Waits until the editor has opened the picture (it reads it asynchronously). */
    async function editorReady(f: ComponentFixture<unknown>): Promise<void> {
      for (let i = 0; i < 100; i++) {
        await new Promise((resolve) => setTimeout(resolve, 10));
        f.detectChanges();
        const save = root(f).querySelector('#avatar-save') as HTMLButtonElement | null;
        if (save && !save.disabled) return;
      }
      throw new Error('the editor did not open the picture');
    }

    it('opens the chosen image in the editor, sends the adjusted square with progress, and shows it', async () => {
      const store = TestBed.inject(AuthStore);
      store.set('tok', USER);
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();
      expect(root(f).querySelector('.initials')!.textContent).toContain('YB');
      expect(root(f).querySelector('#avatar-edit')).toBeNull(); // nothing to edit yet

      choose(f, '#avatar-file', await png());
      await settle(f);
      expect(root(f).querySelector('app-avatar-editor canvas')).not.toBeNull();
      ctrl.expectNone('/api/v1/auth/me/avatar'); // nothing is sent before Save
      await editorReady(f);

      const zoom = root(f).querySelector('#avatar-zoom') as HTMLInputElement;
      zoom.value = '2';
      zoom.dispatchEvent(new Event('input'));
      (root(f).querySelector('#avatar-save') as HTMLElement).click();
      let upload;
      for (let i = 0; i < 100 && !(upload = ctrl.match('/api/v1/auth/me/avatar')[0]); i++) {
        await new Promise((resolve) => setTimeout(resolve, 10));
      }
      expect(upload!.request.method).toBe('PUT');
      const sent = (upload!.request.body as FormData).get('file') as Blob;
      expect(sent.type).toBe('image/jpeg');
      expect(sent.size).toBeLessThan(100 * 1024);
      upload!.event({ type: HttpEventType.UploadProgress, loaded: 30, total: 60 });
      await settle(f);
      expect(root(f).querySelector('.up')!.textContent).toContain('50%');
      expect(root(f).querySelector('app-avatar-editor')).toBeNull();

      upload!.flush({ ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/a1' } });
      await settle(f);
      expect(store.user()!.profile.avatarUrl).toBe('/api/v1/auth/avatars/a1');
      expect(root(f).querySelector('app-avatar img')!.getAttribute('src')).toBe('/api/v1/auth/avatars/a1');
      expect(root(f).querySelector('progress')).toBeNull();
      expect(root(f).querySelector('#avatar-edit')).not.toBeNull();
    });

    it('cancels the editor without sending anything', async () => {
      TestBed.inject(AuthStore).set('tok', USER);
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();

      choose(f, '#avatar-file', await png());
      await settle(f);
      (root(f).querySelector('#avatar-cancel') as HTMLElement).click();
      f.detectChanges();

      expect(root(f).querySelector('app-avatar-editor')).toBeNull();
      ctrl.expectNone('/api/v1/auth/me/avatar');
    });

    it('edits the current picture: opens it in the editor and saves the adjusted one', async () => {
      const store = TestBed.inject(AuthStore);
      store.set('tok', { ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/a1' } });
      const current = await png();
      spyOn(window, 'fetch').and.resolveTo(new Response(current, { status: 200 }));
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();

      (root(f).querySelector('#avatar-edit') as HTMLElement).click();
      await editorReady(f);
      expect(window.fetch).toHaveBeenCalledWith('/api/v1/auth/avatars/a1');

      (root(f).querySelector('#avatar-save') as HTMLElement).click();
      let upload;
      for (let i = 0; i < 100 && !(upload = ctrl.match('/api/v1/auth/me/avatar')[0]); i++) {
        await new Promise((resolve) => setTimeout(resolve, 10));
      }
      expect(upload!.request.method).toBe('PUT');
      upload!.flush({ ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/a2' } });
      await settle(f);
      expect(store.user()!.profile.avatarUrl).toBe('/api/v1/auth/avatars/a2');
    });

    it('says so when the current picture cannot be opened for editing', async () => {
      TestBed.inject(AuthStore).set('tok', { ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/gone' } });
      spyOn(window, 'fetch').and.resolveTo(new Response('', { status: 404 }));
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();

      (root(f).querySelector('#avatar-edit') as HTMLElement).click();
      await settle(f);

      expect(root(f).querySelector('app-avatar-editor')).toBeNull();
      expect(root(f).querySelector('.alert.error')!.textContent).toContain('could not be opened');
    });

    it('refuses a file that is not an image before sending anything', async () => {
      TestBed.inject(AuthStore).set('tok', USER);
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();

      choose(f, '#avatar-file', new File(['hello'], 'notes.txt', { type: 'text/plain' }));
      await settle(f);

      ctrl.expectNone('/api/v1/auth/me/avatar');
      expect(root(f).querySelector('.alert.error')!.textContent).toContain('JPEG, PNG or WebP');
    });

    it('removes the picture', async () => {
      const store = TestBed.inject(AuthStore);
      store.set('tok', { ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/a1' } });
      const f = TestBed.createComponent(AvatarPicker);
      f.detectChanges();

      (root(f).querySelector('#avatar-remove') as HTMLElement).click();
      const del = ctrl.expectOne('/api/v1/auth/me/avatar');
      expect(del.request.method).toBe('DELETE');
      del.flush(USER);
      await settle(f);

      expect(store.user()!.profile.avatarUrl).toBeUndefined();
      expect(root(f).querySelector('.initials')).not.toBeNull();
    });

    it('is shown in the header in place of the initials', () => {
      TestBed.inject(AuthStore).set('tok', { ...USER, profile: { ...USER.profile, avatarUrl: '/api/v1/auth/avatars/a1' } });
      const f = TestBed.createComponent(Header);
      f.detectChanges();
      expect(root(f).querySelector('a.user img')!.getAttribute('src')).toBe('/api/v1/auth/avatars/a1');
      TestBed.tick();
      ctrl.match('/api/v1/auth/me/inbox/unread-count').forEach((r) => r.flush({ unread: 0 })); // the bell asks once
    });
  });
});
