import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Project } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { CvPanel } from './cv-panel';
import { MyPortfolio } from './my-portfolio';
import { ProjectDrawer } from './project-drawer';
import { ProjectImages } from './project-images';
import { StudentPortfolio } from './student-portfolio';

const PROJECT: Project = {
  id: 'p1', title: 'Brand for a cafe', description: 'Logo and menu.', link: 'https://behance.net/me',
  tags: ['logo', 'print'], visible: true, createdAt: '2026-12-01T10:00:00Z', links: [],
  images: [{ id: 'i1', url: '/api/v1/portfolio/images/i1' }, { id: 'i2', url: '/api/v1/portfolio/images/i2' }],
};

async function settle<T>(f: ComponentFixture<T>): Promise<void> {
  await f.whenStable();
  await new Promise((resolve) => setTimeout(resolve, 0));
  f.detectChanges();
}

describe('portfolio screens', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;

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

  it('lists my projects with their cover, tags and state, and hides one on request', async () => {
    const f = TestBed.createComponent(MyPortfolio);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]);
    await settle(f);

    expect(root(f).textContent).toContain('Brand for a cafe');
    expect(root(f).textContent).toContain('logo');
    expect(root(f).querySelector('img.cover')?.getAttribute('src')).toBe('/api/v1/portfolio/images/i1');
    expect(root(f).querySelector('.tag.ok')?.textContent).toContain('Visible');

    const hide = Array.from(root(f).querySelectorAll('button')).find((b) => b.textContent?.includes('Hide'))!;
    hide.click();
    const request = ctrl.expectOne('/api/v1/portfolio/projects/p1/visibility');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ visible: false });
    request.flush({ ...PROJECT, visible: false });
    await settle(f);
    expect(root(f).textContent).toContain('Hidden');
    expect(root(f).textContent).toContain('Make visible');
  });

  it('deletes a project only after confirmation, and says so when there is none', async () => {
    const f = TestBed.createComponent(MyPortfolio);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]);
    await settle(f);
    const del = () => Array.from(root(f).querySelectorAll('button')).find((b) => b.textContent?.includes('Delete'))!;

    spyOn(window, 'confirm').and.returnValue(false);
    del().click();
    ctrl.expectNone('/api/v1/portfolio/projects/p1');

    (window.confirm as jasmine.Spy).and.returnValue(true);
    del().click();
    ctrl.expectOne('/api/v1/portfolio/projects/p1').flush(null);
    await settle(f);
    expect(root(f).textContent).toContain('You have no project yet');
  });

  it('opens the new-project form in a side panel over the list, and closes it with the cross, the backdrop or Escape', async () => {
    const f = TestBed.createComponent(MyPortfolio);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]);
    await settle(f);
    expect(root(f).querySelector('app-project-drawer')).toBeNull();

    (root(f).querySelector('#pf-new') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('app-project-drawer aside[role="dialog"]')).not.toBeNull();
    expect(root(f).textContent).toContain('Brand for a cafe'); // the list stays behind the panel

    (root(f).querySelector('#drawer-close') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('app-project-drawer')).toBeNull();

    (root(f).querySelector('#pf-new') as HTMLElement).click();
    f.detectChanges();
    (root(f).querySelector('.backdrop') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('app-project-drawer')).toBeNull();

    (root(f).querySelector('#pf-new') as HTMLElement).click();
    f.detectChanges();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    f.detectChanges();
    expect(root(f).querySelector('app-project-drawer')).toBeNull();
  });

  it('edits a project in the panel and reloads the list when it is saved', async () => {
    const f = TestBed.createComponent(MyPortfolio);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]);
    await settle(f);

    const edit = Array.from(root(f).querySelectorAll('.actions button')).find((b) => b.textContent?.includes('Edit'))!;
    (edit as HTMLElement).click();
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]); // the panel loads the project
    await settle(f);
    expect((root(f).querySelector('#title') as HTMLInputElement).value).toBe('Brand for a cafe');

    (root(f).querySelector('app-project-drawer form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    ctrl.expectOne('/api/v1/portfolio/projects/p1').flush({ ...PROJECT, title: 'Renamed' });
    await settle(f);
    ctrl.expectOne('/api/v1/portfolio/projects').flush([{ ...PROJECT, title: 'Renamed' }]); // the list behind reloads
    await settle(f);
    expect(root(f).textContent).toContain('Renamed');
  });

  it('sends the tags as a list and goes on to the images; the server problems appear next to their field', async () => {
    const f = TestBed.createComponent(ProjectDrawer);
    let changed = 0;
    f.componentInstance.changed.subscribe(() => changed++);
    f.detectChanges();
    const form = (f.componentInstance as unknown as { form: ProjectFormGroup }).form;
    form.setValue({ title: 'T', description: 'D', link: 'ftp://x', tags: ' logo, ,print ', visible: false });
    (root(f).querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const first = ctrl.expectOne('/api/v1/portfolio/projects');
    expect(first.request.body).toEqual({ title: 'T', description: 'D', link: 'ftp://x', tags: ['logo', 'print'], visible: false });
    first.flush({ errors: [{ field: 'link', code: 'LINK_FORMAT' }], code: 'VALIDATION_FAILED' }, { status: 422, statusText: 'x' });
    await settle(f);
    expect(root(f).textContent).toContain('Enter an address starting with https://');
    expect(root(f).querySelector('app-project-images')).toBeNull();
    expect(changed).toBe(0);

    form.patchValue({ link: '' });
    (root(f).querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const second = ctrl.expectOne('/api/v1/portfolio/projects');
    expect(second.request.body.link).toBeUndefined();
    second.flush({ ...PROJECT, id: 'new1' });
    await settle(f);
    expect(changed).toBe(1);
    expect(root(f).querySelector('app-project-images')).not.toBeNull(); // the same panel goes on to the images
  });

  it('edits an existing project, filled from the server, and shows its images', async () => {
    const f = TestBed.createComponent(ProjectDrawer);
    f.componentRef.setInput('id', 'p1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/projects').flush([PROJECT]);
    await settle(f);
    expect((root(f).querySelector('#title') as HTMLInputElement).value).toBe('Brand for a cafe');
    expect((root(f).querySelector('#tags') as HTMLInputElement).value).toBe('logo, print');
    expect(root(f).querySelectorAll('.thumbs img').length).toBe(2);

    (root(f).querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit'));
    const put = ctrl.expectOne('/api/v1/portfolio/projects/p1');
    expect(put.request.method).toBe('PUT');
    put.flush(PROJECT);
    await settle(f);
    expect(root(f).textContent).toContain('Project saved.');
  });

  it('refuses a wrong image before uploading it, and uploads a good one as a file', async () => {
    const f = TestBed.createComponent(ProjectImages);
    f.componentRef.setInput('projectId', 'p1');
    f.detectChanges();
    const pick = (file: File) => (f.componentInstance as unknown as { pick(e: Event): Promise<void> })
      .pick({ target: { files: [file], value: 'x' } } as unknown as Event);

    await pick(new File(['%PDF'], 'a.pdf', { type: 'application/pdf' }));
    await settle(f);
    expect(root(f).textContent).toContain('Use a JPG or PNG image.');
    await pick(new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'big.png', { type: 'image/png' }));
    await settle(f);
    expect(root(f).textContent).toContain('larger than 5 MB');
    ctrl.expectNone('/api/v1/portfolio/projects/p1/images');

    const done = pick(new File([new Uint8Array(10)], 'a.png', { type: 'image/png' }));
    const upload = ctrl.expectOne('/api/v1/portfolio/projects/p1/images');
    expect(upload.request.body instanceof FormData).toBeTrue();
    expect((upload.request.body as FormData).get('file')).toBeTruthy();
    upload.flush({ id: 'n1', url: '/api/v1/portfolio/images/n1' });
    await done;
    await settle(f);
    expect(root(f).querySelectorAll('.thumbs img').length).toBe(1);

    Array.from(root(f).querySelectorAll('button')).find((b) => b.textContent?.includes('Remove'))!.click();
    ctrl.expectOne('/api/v1/portfolio/projects/p1/images/n1').flush(null);
    await settle(f);
    expect(root(f).querySelectorAll('.thumbs img').length).toBe(0);
  });

  it('shows the server message when an upload is refused', async () => {
    const f = TestBed.createComponent(ProjectImages);
    f.componentRef.setInput('projectId', 'p1');
    f.detectChanges();
    const done = (f.componentInstance as unknown as { pick(e: Event): Promise<void> })
      .pick({ target: { files: [new File([new Uint8Array(10)], 'a.png', { type: 'image/png' })], value: '' } } as unknown as Event);
    ctrl.expectOne('/api/v1/portfolio/projects/p1/images')
      .flush({ code: 'VALIDATION_FAILED', errors: [{ field: 'file', code: 'TOO_MANY_IMAGES' }] }, { status: 422, statusText: 'x' });
    await done;
    await settle(f);
    expect(root(f).textContent).toContain('A project holds up to 6 images.');
  });

  it('shows a visitor only what the server returns, or says there is nothing', async () => {
    const f = TestBed.createComponent(StudentPortfolio);
    f.componentRef.setInput('studentId', 's1');
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/students/s1/projects').flush([PROJECT]);
    await settle(f);
    ctrl.expectOne('/api/v1/portfolio/students/s1/links').flush([
      { id: 'l1', kind: 'VIDEO', label: 'Showreel', url: 'https://youtu.be/abc' }]);
    await settle(f);
    ctrl.expectOne('/api/v1/reviews/students/s1').flush({ average: 4.5, count: 1, items: [{ stars: 5,
      comment: 'Clear and fast', authorName: 'Café Lune', authorRole: 'BUSINESS', opportunityTitle: 'Logo',
      createdAt: '2026-12-01T10:00:00Z' }] });
    await settle(f);
    expect(root(f).textContent).toContain('Brand for a cafe');
    expect(root(f).textContent).toContain('Clear and fast');
    expect(root(f).querySelector('#public-links a')!.getAttribute('href')).toBe('https://youtu.be/abc');
    expect(root(f).textContent).toContain('4.5');
    expect(root(f).querySelector('button.btn-primary')).toBeNull();

    const g = TestBed.createComponent(StudentPortfolio);
    g.componentRef.setInput('studentId', 's2');
    g.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/students/s2/projects').flush([]);
    await settle(g);
    ctrl.expectOne('/api/v1/portfolio/students/s2/links').flush([]);
    await settle(g);
    ctrl.expectOne('/api/v1/reviews/students/s2').flush({ average: 0, count: 0, items: [] });
    await settle(g);
    expect(root(g).textContent).toContain('no visible project yet');
    expect(root(g).textContent).not.toContain('Reviews');
  });

  it('lets a student add, replace and remove the CV, and refuses anything but a small PDF', async () => {
    const f = TestBed.createComponent(CvPanel);
    f.detectChanges();
    ctrl.expectOne('/api/v1/portfolio/cv').flush({ present: false });
    await settle(f);
    expect(root(f).textContent).toContain('No CV yet.');

    const pick = (file: File) => {
      const input = root(f).querySelector('input[type=file]') as HTMLInputElement;
      const data = new DataTransfer();
      data.items.add(file);
      input.files = data.files;
      input.dispatchEvent(new Event('change'));
    };

    pick(new File(['hello'], 'notes.txt', { type: 'text/plain' }));
    await settle(f);
    expect(root(f).textContent).toContain('Use a PDF file.');
    ctrl.expectNone('/api/v1/portfolio/cv');

    pick(new File(['%PDF-1.4'], 'my cv.pdf', { type: 'application/pdf' }));
    await settle(f);
    const upload = ctrl.expectOne('/api/v1/portfolio/cv');
    expect(upload.request.method).toBe('PUT');
    expect(upload.request.body instanceof FormData).toBeTrue();
    upload.flush({ present: true, fileName: 'my cv.pdf', sizeBytes: 8, uploadedAt: '2026-12-10T10:00:00Z' });
    await settle(f);
    expect(root(f).textContent).toContain('my cv.pdf');
    expect(root(f).textContent).toContain('Replace');

    ([...root(f).querySelectorAll('button')].find((b) => b.textContent?.includes('Remove')) as HTMLButtonElement).click();
    const del = ctrl.expectOne('/api/v1/portfolio/cv');
    expect(del.request.method).toBe('DELETE');
    del.flush(null, { status: 204, statusText: 'No Content' });
    await settle(f);
    expect(root(f).textContent).toContain('No CV yet.');
  });
});

type ProjectFormGroup = import('@angular/forms').FormGroup<{
  title: import('@angular/forms').FormControl<string>; description: import('@angular/forms').FormControl<string>;
  link: import('@angular/forms').FormControl<string>; tags: import('@angular/forms').FormControl<string>;
  visible: import('@angular/forms').FormControl<boolean>;
}>;
