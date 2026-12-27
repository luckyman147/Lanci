import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { DocKind } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { CameraCapture } from './camera-capture';
import { VerificationSteps } from './steps';
import { VerificationStore } from './verification-store';

const MAX_BYTES = 5 * 1024 * 1024;
const TYPES = ['image/jpeg', 'image/png', 'application/pdf'];

type Slot = { busy: boolean; error: string; preview: string | null; name: string; size: number } | null;

/** W05: step 2 of 3. One card per file; each file is checked on the server and the answer says why. */
@Component({
  selector: 'app-verification-documents',
  imports: [VerificationSteps, CameraCapture],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="top">
        <div>
          <h1>{{ t('ver_docs_title') }}</h1>
          <p class="muted">{{ t('ver_docs_lead') }}</p>
        </div>
        <app-verification-steps [current]="2" />
      </div>

      <section class="sheet consent" [class.accepted]="consented()">
        <label class="checkbox">
          <input type="checkbox" [checked]="consented()" [disabled]="consented() || consentBusy()" (change)="accept()" />
          <span>{{ t('ver_consent', { v: store.state()?.currentPrivacyVersion ?? '' }) }}
            <button type="button" class="link" (click)="notice.set(!notice())" [attr.aria-expanded]="notice()">
              {{ t('ver_notice_link') }}</button></span>
        </label>
        @if (notice()) { <p class="small notice">{{ t('ver_notice_body') }}</p> }
        @if (consentError()) { <div class="alert error" role="alert">{{ consentError() }}</div> }
      </section>

      <div class="cards">
        @for (kind of kinds; track kind) {
          <section class="sheet stack">
            <div class="head">
              <h3>{{ t(label(kind)) }}</h3>
              @if (accepted(kind)) { <span class="tag ok">✓ {{ t('ver_accepted') }}</span> }
            </div>
            @if (slot(kind)?.preview) { <img class="preview" [src]="slot(kind)!.preview" alt="" /> }
            @else if (accepted(kind)) { <div class="preview file" aria-hidden="true">PDF · JPG · PNG</div> }
            @else {
              <div class="drop" [class.over]="over() === kind" [class.off]="!consented()"
                   (dragover)="$event.preventDefault(); over.set(kind)" (dragleave)="over.set(null)"
                   (drop)="$event.preventDefault(); over.set(null); pick(kind, $event.dataTransfer?.files?.[0])">
                <strong>{{ slot(kind)?.busy ? t('ver_uploading') : t('ver_drop') }}</strong>
                <span class="small">{{ t('ver_or_choose') }}</span>
              </div>
            }
            @if (slot(kind)?.error) { <span class="error-text" role="alert">{{ slot(kind)!.error }}</span> }
            @if (accepted(kind)) {
              <span class="small">{{ file(kind)?.fileName }} · {{ mb(file(kind)?.sizeBytes) }} {{ t('ver_unit') }}</span>
              @for (w of warnings(kind); track w) { <span class="small warn" role="status">{{ t(w) }}</span> }
            }
            <div class="row">
              <label class="btn pick" [class.disabled]="!consented() || !!slot(kind)?.busy">
                {{ accepted(kind) ? t('ver_replace') : t('ver_pick') }}
                <input type="file" class="sr-only" accept="image/jpeg,image/png,application/pdf"
                       [disabled]="!consented() || !!slot(kind)?.busy" (change)="onFile(kind, $event)" />
              </label>
              @if (hasCamera) {
                <button type="button" class="btn pick" [id]="'cam-' + kind" [disabled]="!consented() || !!slot(kind)?.busy"
                        (click)="camera.set(kind)">{{ t('cam_open') }}</button>
              } @else {
                <label class="btn pick camera" [class.disabled]="!consented() || !!slot(kind)?.busy">
                  {{ t('ver_camera') }}
                  <input type="file" class="sr-only" accept="image/*" capture="environment"
                         [disabled]="!consented() || !!slot(kind)?.busy" (change)="onFile(kind, $event)" />
                </label>
              }
            </div>
          </section>
        }
      </div>

      @if (camera(); as shooting) {
        <app-camera-capture [title]="t(label(shooting))" (captured)="fromCamera(shooting, $event)" (closed)="camera.set(null)" />
      }
      @if (message()) { <div class="alert error" role="alert">{{ message() }}</div> }
      <section class="sheet bar">
        <span class="small">{{ consented() ? '' : t('ver_consent_first') }}</span>
        <div class="row">
          <button class="btn" type="button" (click)="back()">{{ t('ver_back') }}</button>
          <button class="btn btn-primary" type="button" [disabled]="!ready() || submitting()" (click)="submit()">
            {{ t('ver_submit') }}</button>
        </div>
      </section>
    </main>
  `,
  styles: `
    .top { display: flex; justify-content: space-between; align-items: end; gap: 24px; flex-wrap: wrap; margin-bottom: 24px; }
    .top h1 { font-size: 34px; margin-bottom: 6px; }
    .consent { margin-bottom: 16px; padding: 18px 22px; }
    .consent.accepted { border-color: #bfe3d1; }
    .link { background: none; border: 0; padding: 0; color: var(--blue); font: inherit; font-weight: 600; cursor: pointer; }
    .notice { margin-top: 10px; max-width: 80ch; line-height: 1.55; }
    .cards { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 16px; }
    .head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .tag { font-size: 12px; font-weight: 600; border-radius: var(--r-field); padding: 3px 9px; }
    .small.warn { color: #6b4709; background: #fffaf0; border-inline-start: 3px solid var(--amber); padding: 4px 8px; }
    .tag.ok { background: #e3f6ec; color: #0e6a43; }
    .drop { border: 2px dashed #b7c3ec; border-radius: var(--r-field); background: #f7f9ff; min-height: 150px; display: grid;
      place-content: center; text-align: center; gap: 4px; padding: 16px; color: var(--blue-dark); }
    .drop.over { background: var(--tint); border-color: var(--blue); }
    .drop.off { opacity: 0.55; border-color: var(--rule); color: var(--muted); }
    .preview { width: 100%; height: 150px; object-fit: cover; border-radius: var(--r-field); border: 1px solid var(--rule); }
    .preview.file { display: grid; place-items: center; background: #f1f3fa; color: var(--muted); font-weight: 600; }
    .pick { padding: 8px 14px; font-size: 13px; cursor: pointer; position: relative; }
    .pick.disabled { opacity: 0.5; cursor: not-allowed; }
    .pick:focus-within { outline: 3px solid #9db8ff; outline-offset: 2px; }
    .camera { display: none; }
    @media (pointer: coarse) { .camera { display: inline-flex; } }
    .bar { display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap; padding: 16px 22px; }
    @media (max-width: 900px) { .cards { grid-template-columns: 1fr; } }
  `,
})
export class VerificationDocumentsPage implements OnInit {
  protected readonly store = inject(VerificationStore);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly kinds: DocKind[] = ['STUDENT_CARD', 'CIN_FRONT', 'CIN_BACK'];
  protected readonly slots = signal<Record<DocKind, Slot>>({ STUDENT_CARD: null, CIN_FRONT: null, CIN_BACK: null });
  protected readonly over = signal<DocKind | null>(null);
  /** The document being photographed with the camera of the device, if any. */
  protected readonly camera = signal<DocKind | null>(null);
  /** True where the page can open the camera itself (a secure page and a browser that allows it). */
  protected readonly hasCamera = !!navigator.mediaDevices?.getUserMedia;
  protected readonly notice = signal(false);
  protected readonly consentBusy = signal(false);
  protected readonly consentError = signal('');
  protected readonly submitting = signal(false);
  protected readonly message = signal('');

  protected readonly consented = computed(() => {
    const s = this.store.state();
    return !!s?.consent && s.consent.version === s.currentPrivacyVersion;
  });
  protected readonly ready = computed(() =>
    this.consented() && this.kinds.every((k) => this.accepted(k)) && this.kinds.every((k) => !this.slot(k)?.busy));

  constructor() {
    inject(DestroyRef).onDestroy(() => Object.values(this.slots()).forEach((s) => s?.preview && URL.revokeObjectURL(s.preview)));
  }

  async ngOnInit(): Promise<void> {
    const state = await this.store.load();
    if (state.status === 'NOT_STARTED' || !state.details) {
      await this.router.navigateByUrl('/app/verification/details');
    } else if (state.status !== 'DRAFT') {
      await this.router.navigateByUrl('/app/verification');
    }
  }

  protected label(kind: DocKind) {
    return `ver_doc_${kind}` as const;
  }

  protected slot(kind: DocKind): Slot {
    return this.slots()[kind];
  }

  protected file(kind: DocKind) {
    return this.store.state()?.documents.find((d) => d.kind === kind);
  }

  protected accepted(kind: DocKind): boolean {
    return !!this.file(kind) && !this.slot(kind)?.error;
  }

  /** Reading the photo is only a hint: these never stop the student, they suggest checking or retaking it. */
  protected warnings(kind: DocKind): ('ver_ocr_name' | 'ver_ocr_cin')[] {
    const ocr = this.file(kind)?.ocr;
    if (ocr?.status !== 'READ') return [];
    return [...(ocr.nameFound === false ? (['ver_ocr_name'] as const) : []),
      ...(ocr.cinFound === false ? (['ver_ocr_cin'] as const) : [])];
  }

  protected mb(bytes = 0): string {
    return (bytes / (1024 * 1024)).toFixed(1);
  }

  protected onFile(kind: DocKind, event: Event): void {
    const input = event.target as HTMLInputElement;
    this.pick(kind, input.files?.[0]);
    input.value = '';
  }

  /** The photo is handled like any chosen file: checked, shown and sent. */
  protected fromCamera(kind: DocKind, file: File): void {
    this.camera.set(null);
    void this.pick(kind, file);
  }

  protected async accept(): Promise<void> {
    this.consentBusy.set(true);
    this.consentError.set('');
    try {
      await this.store.acceptConsent(this.store.state()?.currentPrivacyVersion ?? '');
    } catch (e) {
      this.consentError.set(describe(e, this.i18n).message);
    } finally {
      this.consentBusy.set(false);
    }
  }

  /** The browser checks what it can at once; the server has the last word (real type, sharpness, scan). */
  protected async pick(kind: DocKind, file: File | undefined): Promise<void> {
    if (!file || !this.consented()) return;
    if (file.size > MAX_BYTES) return this.fail(kind, 'vf_FILE_TOO_LARGE');
    if (!TYPES.includes(file.type)) return this.fail(kind, 'vf_FILE_TYPE');
    const preview = file.type.startsWith('image/') ? URL.createObjectURL(file) : null;
    this.setSlot(kind, { busy: true, error: '', preview, name: file.name, size: file.size });
    try {
      await this.store.upload(kind, file);
      this.setSlot(kind, { busy: false, error: '', preview, name: file.name, size: file.size });
    } catch (e) {
      if (preview) URL.revokeObjectURL(preview);
      this.setSlot(kind, { busy: false, error: describe(e, this.i18n).message, preview: null, name: '', size: 0 });
    }
  }

  protected back(): void {
    void this.router.navigateByUrl('/app/verification/details');
  }

  protected async submit(): Promise<void> {
    this.submitting.set(true);
    this.message.set('');
    try {
      await this.store.submit();
      await this.router.navigateByUrl('/app/verification');
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.message.set(problem.message);
    } finally {
      this.submitting.set(false);
    }
  }

  private fail(kind: DocKind, key: 'vf_FILE_TOO_LARGE' | 'vf_FILE_TYPE'): void {
    this.setSlot(kind, { busy: false, error: this.t(key), preview: null, name: '', size: 0 });
  }

  private setSlot(kind: DocKind, slot: Slot): void {
    this.slots.update((all) => ({ ...all, [kind]: slot }));
  }
}
