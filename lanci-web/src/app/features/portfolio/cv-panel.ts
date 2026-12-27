import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { firstValueFrom } from 'rxjs';
import { CvInfo } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { followUpload } from '../../core/http/upload';
import { UploadProgress } from '../../shared/upload-progress';
import { describe, problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

const MAX_BYTES = 5 * 1024 * 1024;

/** The one CV (PDF) a student keeps. It is attached to applications; the file is never shown back by an address. */
@Component({
  selector: 'app-cv-panel',
  imports: [UploadProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet stack" aria-labelledby="cv-title">
      <h2 id="cv-title">{{ t('cv_title') }}</h2>
      <p class="muted">{{ t('cv_lead') }}</p>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <app-upload-progress [value]="progress()" [name]="fileName()" />
      @if (cv(); as info) {
        <p>
          @if (info.present) { {{ t('cv_current', { name: info.fileName ?? '', date: date(info.uploadedAt) }) }} }
          @else { <span class="muted">{{ t('cv_none') }}</span> }
        </p>
        <div class="row">
          <label class="btn" [class.btn-primary]="!info.present" [attr.aria-disabled]="busy()">
            {{ t(info.present ? 'cv_replace' : 'cv_upload') }}
            <input type="file" accept="application/pdf,.pdf" (change)="pick($event)" [disabled]="busy()" hidden />
          </label>
          @if (info.present) {
            <button type="button" class="btn" id="cv-preview" (click)="preview()" [disabled]="busy()">{{ t('cv_preview') }}</button>
            <button type="button" class="btn" (click)="remove()" [disabled]="busy()">{{ t('cv_remove') }}</button>
          }
        </div>
      }
    </section>
    @if (viewer(); as v) {
      <div class="backdrop" (click)="closePreview()"></div>
      <div class="viewer" id="cv-viewer" role="dialog" aria-modal="true" [attr.aria-label]="t('cv_preview')">
        <header class="head">
          <strong class="file">{{ v.name }}</strong>
          <a class="btn" id="cv-newtab" [href]="v.raw" target="_blank" rel="noopener">{{ t('cv_new_tab') }}</a>
          <button type="button" class="x" id="cv-close" [attr.aria-label]="t('mo_close')" (click)="closePreview()">×</button>
        </header>
        <iframe class="pdf" [src]="v.safe" [title]="v.name"></iframe>
      </div>
    }
  `,
  styles: `
    .backdrop { position: fixed; inset: 0; z-index: 1000; background: rgba(11, 16, 48, 0.55); }
    .viewer { position: fixed; inset: 4vh 6vw; z-index: 1001; background: #fff; display: flex; flex-direction: column;
      box-shadow: 0 12px 40px rgba(11, 16, 48, 0.35); }
    .head { display: flex; align-items: center; gap: 12px; padding: 12px 16px; border-bottom: 1px solid var(--rule); }
    .file { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .x { border: 0; background: none; font-size: 28px; line-height: 1; cursor: pointer; color: var(--muted); padding: 0 6px; }
    .pdf { flex: 1; width: 100%; border: 0; }
  `,
  host: { '(document:keydown.escape)': 'closePreview()' },
})
export class CvPanel implements OnInit, OnDestroy {
  private readonly api = inject(PortfolioApi);
  private readonly i18n = inject(I18n);
  private readonly sanitizer = inject(DomSanitizer);
  protected readonly t = this.i18n.t;
  /** The CV open in the preview window: its name and the address of the file held in memory. */
  protected readonly viewer = signal<{ name: string; raw: string; safe: SafeResourceUrl } | null>(null);
  protected readonly cv = signal<CvInfo | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  /** How much of the PDF being sent has left, 0 to 100, or null when nothing is being sent. */
  protected readonly progress = signal<number | null>(null);
  protected readonly fileName = signal('');

  async ngOnInit(): Promise<void> {
    await this.run(async () => this.cv.set(await firstValueFrom(this.api.cv())));
  }

  protected async pick(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    const local = this.check(file);
    if (local) {
      this.error.set(this.t(local));
      return;
    }
    this.fileName.set(file.name);
    await this.run(async () => this.cv.set(await followUpload(this.api.uploadCv(file), this.progress)));
  }

  /** Reads the CV back from the server and shows it in a window over the page. */
  protected async preview(): Promise<void> {
    await this.run(async () => {
      const file = await firstValueFrom(this.api.cvFile());
      const raw = URL.createObjectURL(new Blob([file], { type: 'application/pdf' }));
      this.viewer.set({ name: this.cv()?.fileName ?? 'CV', raw, safe: this.sanitizer.bypassSecurityTrustResourceUrl(raw) });
    });
  }

  protected closePreview(): void {
    const open = this.viewer();
    if (open) {
      URL.revokeObjectURL(open.raw);
      this.viewer.set(null);
    }
  }

  ngOnDestroy(): void {
    this.closePreview();
  }

  protected async remove(): Promise<void> {
    await this.run(async () => {
      await firstValueFrom(this.api.removeCv());
      this.cv.set({ present: false });
    });
  }

  protected date(iso?: string): string {
    return iso ? new Date(iso).toLocaleDateString(this.i18n.lang()) : '';
  }

  private check(file: File): 'cv_err_FILE_TYPE' | 'cv_err_FILE_TOO_LARGE' | null {
    if (file.type !== 'application/pdf' && !file.name.toLowerCase().endsWith('.pdf')) return 'cv_err_FILE_TYPE';
    return file.size > MAX_BYTES ? 'cv_err_FILE_TOO_LARGE' : null;
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await action();
    } catch (e) {
      const key = `cv_err_${problemOf(e).errors?.[0]?.code}`;
      this.error.set(this.i18n.has(key) ? this.t(key) : describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
