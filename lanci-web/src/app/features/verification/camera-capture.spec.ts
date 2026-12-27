import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideZonelessChangeDetection } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { VerificationState } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';
import { CameraCapture } from './camera-capture';
import { VerificationDocumentsPage } from './documents-page';
import { VerificationStore } from './verification-store';

/** A real video stream made from a canvas, so the page can be tested without a camera. */
function fakeCamera(): { stream: MediaStream; stopped: () => boolean } {
  const canvas = document.createElement('canvas');
  canvas.width = 640;
  canvas.height = 480;
  const context = canvas.getContext('2d')!;
  const paint = () => {
    context.fillStyle = '#336';
    context.fillRect(0, 0, 640, 480);
    context.fillStyle = '#fff';
    context.fillRect(40, 40, 300, 200);
  };
  paint();
  const timer = setInterval(paint, 50);
  const stream = canvas.captureStream(15);
  stream.getTracks().forEach((track) => track.addEventListener('ended', () => clearInterval(timer)));
  return { stream, stopped: () => stream.getTracks().every((t) => t.readyState === 'ended') };
}

describe('taking a photo of a document with the camera', () => {
  let ctrl: HttpTestingController;
  const root = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement;
  const until = async (f: ComponentFixture<unknown>, ready: () => boolean) => {
    for (let i = 0; i < 100 && !ready(); i++) {
      await new Promise((resolve) => setTimeout(resolve, 20));
      f.detectChanges();
    }
    expect(ready()).withContext('the page did not reach the expected state').toBeTrue();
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

  it('shows the live view, takes a photo, lets the person check it, and hands over a JPEG file', async () => {
    const camera = fakeCamera();
    const ask = spyOn(navigator.mediaDevices, 'getUserMedia').and.resolveTo(camera.stream);
    const f = TestBed.createComponent(CameraCapture);
    f.componentRef.setInput('title', 'Student card');
    let file: File | undefined;
    f.componentInstance.captured.subscribe((x) => (file = x));
    f.detectChanges();

    await until(f, () => !(root(f).querySelector('#cam-take') as HTMLButtonElement).disabled);
    expect((ask.calls.mostRecent().args[0] as MediaStreamConstraints).video).toEqual(jasmine.objectContaining({ facingMode: { ideal: 'environment' } }));
    expect(root(f).querySelector('.frame')).not.toBeNull(); // the frame to place the card in

    (root(f).querySelector('#cam-take') as HTMLElement).click();
    await until(f, () => !!root(f).querySelector('#cam-use'));
    expect(root(f).querySelector('.stage img')).not.toBeNull();

    (root(f).querySelector('#cam-retake') as HTMLElement).click();
    await until(f, () => !!root(f).querySelector('#cam-take'));
    expect(root(f).querySelector('.stage img')).toBeNull();

    (root(f).querySelector('#cam-take') as HTMLElement).click();
    await until(f, () => !!root(f).querySelector('#cam-use'));
    (root(f).querySelector('#cam-use') as HTMLElement).click();

    expect(file!.type).toBe('image/jpeg');
    expect(file!.name).toBe('student-card.jpg');
    expect(file!.size).toBeGreaterThan(500);
    expect(camera.stopped()).toBeTrue(); // the camera light goes off
  });

  it('turns the camera off when the window is closed without a photo', async () => {
    const camera = fakeCamera();
    spyOn(navigator.mediaDevices, 'getUserMedia').and.resolveTo(camera.stream);
    const f = TestBed.createComponent(CameraCapture);
    f.componentRef.setInput('title', 'CIN, front');
    let closed = 0;
    f.componentInstance.closed.subscribe(() => closed++);
    f.detectChanges();
    await until(f, () => !(root(f).querySelector('#cam-take') as HTMLButtonElement).disabled);

    (root(f).querySelector('#cam-close') as HTMLElement).click();

    expect(closed).toBe(1);
    expect(camera.stopped()).toBeTrue();
  });

  it('explains a refused camera and offers to go back to uploading a file', async () => {
    spyOn(navigator.mediaDevices, 'getUserMedia').and.rejectWith(new DOMException('no', 'NotAllowedError'));
    const f = TestBed.createComponent(CameraCapture);
    f.componentRef.setInput('title', 'Student card');
    f.detectChanges();
    await until(f, () => !!root(f).querySelector('.alert.error'));

    expect(root(f).querySelector('.alert.error')!.textContent).toContain('Camera access was refused');
    expect(root(f).querySelector('#cam-take')).toBeNull();
  });

  it('says so when the device has no camera', async () => {
    spyOn(navigator.mediaDevices, 'getUserMedia').and.rejectWith(new DOMException('none', 'NotFoundError'));
    const f = TestBed.createComponent(CameraCapture);
    f.componentRef.setInput('title', 'Student card');
    f.detectChanges();
    await until(f, () => !!root(f).querySelector('.alert.error'));

    expect(root(f).querySelector('.alert.error')!.textContent).toContain('No camera was found');
  });

  it('on the documents page: opens for the chosen document and uploads the photo like a file', async () => {
    spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
    const camera = fakeCamera();
    spyOn(navigator.mediaDevices, 'getUserMedia').and.resolveTo(camera.stream);
    const state: VerificationState = {
      status: 'DRAFT', attempt: 1, attemptsBeforeSeniorReview: 3, currentPrivacyVersion: '1.0', documents: [],
      consent: { version: '1.0', acceptedAt: '2026-12-14T09:00:00Z' },
      details: { fullName: 'Y B', cin: '01234567', birthDate: '2005-03-14', phone: '+216 20 123 456', school: 'ISTICOM Sousse',
        fieldOfStudy: 'CS', studentNumber: 'X1', academicYear: '2026/2027', cardExpiry: '2027-09-30' },
    };
    const f = TestBed.createComponent(VerificationDocumentsPage);
    f.detectChanges();
    ctrl.expectOne('/api/v1/verification/me').flush(state);
    await f.whenStable();
    await new Promise((resolve) => setTimeout(resolve));
    f.detectChanges();
    expect(root(f).querySelector('app-camera-capture')).toBeNull();

    (root(f).querySelector('#cam-CIN_FRONT') as HTMLElement).click();
    f.detectChanges();
    expect(root(f).querySelector('app-camera-capture h2')!.textContent).toContain('CIN, front');
    await until(f, () => !(root(f).querySelector('#cam-take') as HTMLButtonElement).disabled);
    (root(f).querySelector('#cam-take') as HTMLElement).click();
    await until(f, () => !!root(f).querySelector('#cam-use'));
    (root(f).querySelector('#cam-use') as HTMLElement).click();
    await new Promise((resolve) => setTimeout(resolve, 50));

    const request = ctrl.expectOne('/api/v1/verification/me/documents');
    const sent = request.request.body as FormData;
    expect(sent.get('kind')).toBe('CIN_FRONT');
    expect((sent.get('file') as File).type).toBe('image/jpeg');
    request.flush({ ...state, documents: [{ kind: 'CIN_FRONT', fileName: 'cin-front.jpg', sizeBytes: 1000 }] });
    await f.whenStable();
    f.detectChanges();
    expect(root(f).querySelector('app-camera-capture')).toBeNull();
    expect(TestBed.inject(VerificationStore).state()!.documents.length).toBe(1);
    expect(camera.stopped()).toBeTrue();
  });
});
