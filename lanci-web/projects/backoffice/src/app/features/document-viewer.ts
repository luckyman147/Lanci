import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, input, signal, untracked } from '@angular/core';
import { DomSanitizer } from '@angular/platform-browser';
import { firstValueFrom } from 'rxjs';
import { DocKind } from '../core/models';
import { OfficeApi } from '../core/office-api';
import { messageOf } from '../core/problem';

const LIFETIME_SECONDS = 60;

/**
 * One identity document, opened through the server. The file is decrypted on the server, shown from
 * memory only, and dropped after 60 seconds; opening it again is logged again (V-09).
 */
@Component({
  selector: 'bo-document-viewer',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet stack">
      <div class="head">
        <h3>{{ title() }}</h3>
        @if (url()) { <span class="small">Link expires in {{ left() }} s</span> }
      </div>
      <div class="stage" [class.zoomed]="zoomed()">
        @if (!enabled()) {
          <p class="hold small">Claim the case to open this document.</p>
        } @else if (loading()) {
          <span class="spinner" role="status"></span>
        } @else if (url()) {
          @if (type() === 'application/pdf') {
            <iframe title="Document" class="pdf" [src]="safe()!"></iframe>
          } @else {
            <img [src]="url()!" alt="Document" class="photo" [style.transform]="transform()" />
          }
        } @else {
          <div class="hold stack">
            <p class="small">{{ error() || 'The link expired. Opening it again is written to the access log.' }}</p>
            <button type="button" class="btn" (click)="open()">Open again</button>
          </div>
        }
      </div>
      <div class="row">
        <button type="button" class="btn" [disabled]="!url()" (click)="zoomed.set(!zoomed())">{{ zoomed() ? 'Fit' : 'Zoom' }}</button>
        <button type="button" class="btn" [disabled]="!url()" (click)="rotation.set((rotation() + 90) % 360)">Rotate</button>
        @if (kinds().length > 1) {
          <button type="button" class="btn" [disabled]="!enabled() || loading()" (click)="flip()">
            {{ index() === 0 ? 'Show back' : 'Show front' }}</button>
        }
      </div>
    </section>
  `,
  styles: `
    .head { display: flex; justify-content: space-between; align-items: baseline; gap: 8px; }
    .stage { min-height: 230px; border: 1px solid var(--rule); border-radius: var(--r-field); background: #f6f7fb;
      display: grid; place-items: center; overflow: auto; max-height: 420px; }
    .stage.zoomed { place-items: start; }
    .photo { max-width: 100%; max-height: 400px; transition: transform 0.15s; }
    .zoomed .photo { max-width: none; max-height: none; width: 200%; }
    .pdf { width: 100%; height: 400px; border: 0; }
    .hold { padding: 24px; text-align: center; justify-items: center; }
  `,
})
export class DocumentViewer {
  readonly caseId = input.required<string>();
  readonly title = input.required<string>();
  /** The front first; a second kind adds the "Show back" button. */
  readonly kinds = input.required<DocKind[]>();
  /** True once this reviewer holds the case. */
  readonly enabled = input(false);

  private readonly api = inject(OfficeApi);
  private readonly sanitizer = inject(DomSanitizer);

  protected readonly index = signal(0);
  protected readonly url = signal<string | null>(null);
  protected readonly type = signal('');
  protected readonly left = signal(0);
  protected readonly loading = signal(false);
  protected readonly error = signal('');
  protected readonly zoomed = signal(false);
  protected readonly rotation = signal(0);
  private timer: ReturnType<typeof setInterval> | undefined;

  constructor() {
    effect(() => {
      if (this.enabled() && this.caseId()) {
        untracked(() => void this.open());
      }
    });
    inject(DestroyRef).onDestroy(() => this.drop());
  }

  protected transform(): string {
    return `rotate(${this.rotation()}deg)`;
  }

  protected safe() {
    const url = this.url();
    return url ? this.sanitizer.bypassSecurityTrustResourceUrl(url) : null;
  }

  protected flip(): void {
    this.index.update((i) => (i + 1) % this.kinds().length);
    void this.open();
  }

  protected async open(): Promise<void> {
    this.drop();
    this.loading.set(true);
    this.error.set('');
    try {
      const blob = await firstValueFrom(this.api.document(this.caseId(), this.kinds()[this.index()]));
      this.type.set(blob.type);
      this.url.set(URL.createObjectURL(blob));
      this.rotation.set(0);
      this.left.set(LIFETIME_SECONDS);
      this.timer = setInterval(() => this.tick(), 1000);
    } catch (e) {
      this.error.set(messageOf(e));
    } finally {
      this.loading.set(false);
    }
  }

  private tick(): void {
    this.left.update((n) => n - 1);
    if (this.left() <= 0) {
      this.drop();
    }
  }

  private drop(): void {
    clearInterval(this.timer);
    const url = this.url();
    if (url) {
      URL.revokeObjectURL(url);
    }
    this.url.set(null);
  }
}
