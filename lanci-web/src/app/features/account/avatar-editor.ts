import { ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, input, output, signal, viewChild } from '@angular/core';
import { I18n } from '../../core/i18n/i18n';

/** Side of the picture that is kept, in pixels. */
export const AVATAR_SIZE = 256;
const MAX_ZOOM = 3;

/** Why a picture could not be opened. */
export class ImageError extends Error {}

/**
 * Adjust the picture before it is saved: drag it to move, use the slider to zoom. What is inside the square is kept
 * (a small JPEG); the circle shows how it will look. Used for a new photo and for editing the current one.
 */
@Component({
  selector: 'app-avatar-editor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'cancelled.emit()' },
  template: `
    <div class="backdrop" (click)="cancelled.emit()"></div>
    <div class="dialog" role="dialog" aria-modal="true" [attr.aria-label]="t('av_editor_title')">
      <h2>{{ t('av_editor_title') }}</h2>
      <p class="hint">{{ t('av_drag_hint') }}</p>
      <div class="stage">
        <canvas #canvas [width]="size" [height]="size" (pointerdown)="down($event)" (pointermove)="move($event)"
                (pointerup)="up($event)" (pointercancel)="up($event)"></canvas>
      </div>
      <div class="field">
        <label for="avatar-zoom">{{ t('av_zoom') }}</label>
        <input id="avatar-zoom" type="range" min="1" [max]="maxZoom" step="0.01" [value]="zoom()" (input)="setZoom($any($event.target).value)" />
      </div>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <div class="row">
        <button type="button" class="btn btn-primary" id="avatar-save" (click)="save()" [disabled]="!ready()">{{ t('av_save') }}</button>
        <button type="button" class="btn" id="avatar-cancel" (click)="cancelled.emit()">{{ t('sf_cancel') }}</button>
      </div>
    </div>
  `,
  styles: `
    :host { position: fixed; inset: 0; z-index: 1100; display: grid; place-items: center; }
    .backdrop { position: absolute; inset: 0; background: rgba(11, 16, 48, 0.55); }
    .dialog { position: relative; background: #fff; padding: 24px; width: min(360px, calc(100vw - 32px)); display: grid; gap: 14px;
      box-shadow: 0 12px 40px rgba(11, 16, 48, 0.35); }
    h2 { margin: 0; }
    .stage { display: grid; place-items: center; }
    canvas { width: 256px; height: 256px; border-radius: 50%; touch-action: none; cursor: grab; background: #eef0f7;
      outline: 2px solid var(--rule); }
    canvas:active { cursor: grabbing; }
    input[type='range'] { width: 100%; accent-color: var(--blue); }
    .row { display: flex; gap: 8px; }
  `,
})
export class AvatarEditor implements OnInit {
  /** The image to adjust: a file the person chose, or the current picture. */
  readonly source = input.required<Blob>();
  /** The adjusted picture. */
  readonly done = output<Blob>();
  readonly cancelled = output<void>();

  private readonly i18n = inject(I18n);
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  protected readonly t = this.i18n.t;
  protected readonly size = AVATAR_SIZE;
  protected readonly maxZoom = MAX_ZOOM;
  protected readonly zoom = signal(1);
  protected readonly ready = signal(false);
  protected readonly error = signal('');

  private bitmap: ImageBitmap | null = null;
  private offsetX = 0;
  private offsetY = 0;
  private drag: { x: number; y: number } | null = null;

  async ngOnInit(): Promise<void> {
    try {
      this.bitmap = await createImageBitmap(this.source());
    } catch {
      this.error.set(this.t('av_err_type'));
      return;
    }
    this.ready.set(true);
    this.draw();
  }

  protected setZoom(value: string): void {
    this.zoom.set(Math.min(MAX_ZOOM, Math.max(1, Number(value) || 1)));
    this.draw();
  }

  protected down(event: PointerEvent): void {
    this.drag = { x: event.clientX, y: event.clientY };
    (event.target as HTMLElement).setPointerCapture?.(event.pointerId);
  }

  protected move(event: PointerEvent): void {
    if (!this.drag) return;
    // the canvas is shown at its own pixel size, so a pointer pixel is a picture pixel
    this.offsetX += event.clientX - this.drag.x;
    this.offsetY += event.clientY - this.drag.y;
    this.drag = { x: event.clientX, y: event.clientY };
    this.draw();
  }

  protected up(event: PointerEvent): void {
    this.drag = null;
    (event.target as HTMLElement).releasePointerCapture?.(event.pointerId);
  }

  protected save(): void {
    this.draw();
    this.canvas().nativeElement.toBlob((blob) => {
      if (blob) {
        this.done.emit(blob);
      } else {
        this.error.set(this.t('av_err_type'));
      }
    }, 'image/jpeg', 0.85);
  }

  /** Cover the square with the picture at the chosen zoom, shifted by the drag, never leaving an empty edge. */
  private draw(): void {
    const bitmap = this.bitmap;
    const context = this.canvas().nativeElement.getContext('2d');
    if (!bitmap || !context) return;
    const scale = (AVATAR_SIZE / Math.min(bitmap.width, bitmap.height)) * this.zoom();
    const width = bitmap.width * scale;
    const height = bitmap.height * scale;
    const maxX = (width - AVATAR_SIZE) / 2;
    const maxY = (height - AVATAR_SIZE) / 2;
    this.offsetX = Math.max(-maxX, Math.min(maxX, this.offsetX));
    this.offsetY = Math.max(-maxY, Math.min(maxY, this.offsetY));
    context.fillStyle = '#fff'; // a transparent PNG becomes white, not black
    context.fillRect(0, 0, AVATAR_SIZE, AVATAR_SIZE);
    context.drawImage(bitmap, (AVATAR_SIZE - width) / 2 + this.offsetX, (AVATAR_SIZE - height) / 2 + this.offsetY, width, height);
  }
}
