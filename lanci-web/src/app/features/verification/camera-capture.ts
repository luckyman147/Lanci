import { ChangeDetectionStrategy, Component, ElementRef, OnDestroy, OnInit, inject, input, output, signal, viewChild } from '@angular/core';
import { I18n } from '../../core/i18n/i18n';
import { Dictionary } from '../../core/i18n/fr';

/** The longest side of the photo that is kept, in pixels: sharp enough to read a card, small enough to upload. */
export const MAX_SIDE = 1600;

/**
 * Takes a photo of a document with the camera, in the page: live view with a frame to place the card in, then
 * a check (use or retake). The picture never leaves the browser until it is sent as the document.
 */
@Component({
  selector: 'app-camera-capture',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'close()' },
  template: `
    <div class="backdrop" (click)="close()"></div>
    <div class="dialog" role="dialog" aria-modal="true" [attr.aria-label]="title()">
      <header class="head">
        <h2>{{ title() }}</h2>
        <button type="button" class="x" id="cam-close" [attr.aria-label]="t('mo_close')" (click)="close()">×</button>
      </header>
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
        <div><button type="button" class="btn" (click)="close()">{{ t('sf_cancel') }}</button></div>
      } @else {
        <p class="hint">{{ t('cam_hint') }}</p>
        <div class="stage">
          <video #video playsinline muted autoplay [hidden]="!!shot()" (playing)="markLive()" (loadeddata)="markLive()" (resize)="markLive()"></video>
          @if (shot(); as src) { <img [src]="src" [alt]="title()" /> }
          @if (!shot()) { <div class="frame" aria-hidden="true"></div> }
          @if (!live() && !shot()) { <p class="starting" role="status">{{ t('cam_starting') }}</p> }
        </div>
        <div class="row">
          @if (shot()) {
            <button type="button" class="btn btn-primary" id="cam-use" (click)="use()">{{ t('cam_use') }}</button>
            <button type="button" class="btn" id="cam-retake" (click)="retake()">{{ t('cam_retake') }}</button>
          } @else {
            <button type="button" class="btn btn-primary" id="cam-take" (click)="take()" [disabled]="!live()">{{ t('cam_take') }}</button>
            <button type="button" class="btn" (click)="close()">{{ t('sf_cancel') }}</button>
          }
        </div>
      }
    </div>
    <canvas #canvas hidden></canvas>
  `,
  styles: `
    :host { position: fixed; inset: 0; z-index: 1100; display: grid; place-items: center; }
    .backdrop { position: absolute; inset: 0; background: rgba(11, 16, 48, 0.6); }
    .dialog { position: relative; background: #fff; padding: 20px 24px 24px; width: min(640px, calc(100vw - 24px)); max-height: calc(100vh - 24px);
      overflow: auto; display: grid; gap: 12px; box-shadow: 0 12px 40px rgba(11, 16, 48, 0.35); }
    .head { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    .head h2 { margin: 0; font-size: 19px; }
    .x { border: 0; background: none; font-size: 28px; line-height: 1; cursor: pointer; color: var(--muted); padding: 0 6px; }
    .stage { position: relative; background: #0b1030; aspect-ratio: 4 / 3; display: grid; place-items: center; overflow: hidden; }
    video, img { width: 100%; height: 100%; object-fit: contain; display: block; }
    video[hidden] { display: none; }
    .frame { position: absolute; inset: 12% 8%; border: 2px dashed rgba(255, 255, 255, 0.85); pointer-events: none; }
    .starting { position: absolute; color: #fff; }
    .row { display: flex; gap: 8px; flex-wrap: wrap; }
  `,
})
export class CameraCapture implements OnInit, OnDestroy {
  /** What is being photographed, for the window title ("Student card"). */
  readonly title = input.required<string>();
  /** The photo, as a JPEG file ready to be uploaded. */
  readonly captured = output<File>();
  readonly closed = output<void>();

  private readonly i18n = inject(I18n);
  private readonly video = viewChild<ElementRef<HTMLVideoElement>>('video');
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  protected readonly t = this.i18n.t;
  protected readonly live = signal(false);
  protected readonly shot = signal<string | null>(null);
  protected readonly error = signal('');

  private stream: MediaStream | null = null;
  private blob: Blob | null = null;

  async ngOnInit(): Promise<void> {
    const devices = navigator.mediaDevices;
    if (!devices?.getUserMedia) {
      this.error.set(this.t('cam_error'));
      return;
    }
    try {
      this.stream = await devices.getUserMedia({
        video: { facingMode: { ideal: 'environment' }, width: { ideal: 1920 }, height: { ideal: 1080 } }, audio: false,
      });
    } catch (e) {
      this.error.set(this.t(messageFor(e)));
      return;
    }
    const video = this.video()?.nativeElement;
    if (!video) {
      this.stopStream();
      return;
    }
    video.srcObject = this.stream;
    void video.play().then(() => this.markLive(), () => undefined);
  }

  /** The live view is ready once the video has a picture size (the first frame arrived). */
  protected markLive(): void {
    if ((this.video()?.nativeElement.videoWidth ?? 0) > 0) this.live.set(true);
  }

  ngOnDestroy(): void {
    this.stopStream();
    this.clearShot();
  }

  protected take(): void {
    const video = this.video()?.nativeElement;
    if (!video || !video.videoWidth) return;
    const scale = Math.min(1, MAX_SIDE / Math.max(video.videoWidth, video.videoHeight));
    const canvas = this.canvas().nativeElement;
    canvas.width = Math.round(video.videoWidth * scale);
    canvas.height = Math.round(video.videoHeight * scale);
    canvas.getContext('2d')?.drawImage(video, 0, 0, canvas.width, canvas.height);
    canvas.toBlob((blob) => {
      if (!blob) {
        this.error.set(this.t('cam_error'));
        return;
      }
      this.blob = blob;
      this.shot.set(URL.createObjectURL(blob));
    }, 'image/jpeg', 0.92);
  }

  protected retake(): void {
    this.clearShot();
  }

  protected use(): void {
    if (!this.blob) return;
    const file = new File([this.blob], `${this.title().replace(/\W+/g, '-').toLowerCase() || 'document'}.jpg`, { type: 'image/jpeg' });
    this.stopStream();
    this.captured.emit(file);
  }

  protected close(): void {
    this.stopStream();
    this.closed.emit();
  }

  private clearShot(): void {
    const url = this.shot();
    if (url) URL.revokeObjectURL(url);
    this.shot.set(null);
    this.blob = null;
  }

  /** Turns the camera light off. */
  private stopStream(): void {
    this.stream?.getTracks().forEach((track) => track.stop());
    this.stream = null;
  }
}

function messageFor(error: unknown): keyof Dictionary {
  const name = (error as { name?: string } | null)?.name;
  if (name === 'NotAllowedError' || name === 'SecurityError') return 'cam_denied';
  if (name === 'NotFoundError' || name === 'OverconstrainedError') return 'cam_none';
  return 'cam_error';
}
