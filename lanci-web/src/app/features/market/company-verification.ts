import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { CompanyVerificationApi } from '../../core/api/company-verification-api';
import { CompanyDocKind, CompanyVerificationState } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { followUpload } from '../../core/http/upload';
import { I18n } from '../../core/i18n/i18n';
import { UploadProgress } from '../../shared/upload-progress';
import { CameraCapture } from '../verification/camera-capture';

const MAX_BYTES = 5 * 1024 * 1024;
const TYPES = ['image/jpeg', 'image/png', 'application/pdf'];
const KINDS: CompanyDocKind[] = ['REGISTRY_EXTRACT', 'REPRESENTATIVE_ID'];

/**
 * A business proves it is a real company: legal details, the privacy notice, two documents, then a reviewer decides.
 * One page that follows the state of the case: not started or draft (the form), pending, approved, rejected.
 */
@Component({
  selector: 'app-company-verification',
  imports: [ReactiveFormsModule, RouterLink, UploadProgress, CameraCapture],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <h1>{{ t('cv2_title') }}</h1>
      <p class="muted lead">{{ t('cv2_lead') }}</p>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

      @if (state(); as s) {
        @switch (s.status) {
          @case ('PENDING') {
            <section class="sheet stack" id="cv2-pending">
              <span class="tag wait">{{ t('ver_pending_tag') }}</span>
              <h2>{{ t('cv2_pending_title') }}</h2>
              <p class="muted">{{ t('cv2_pending_body') }}</p>
            </section>
          }
          @case ('APPROVED') {
            <section class="sheet stack" id="cv2-approved">
              <span class="tag ok">{{ t('cv2_ok_tag') }}</span>
              <h2>{{ t('cv2_ok_title') }}</h2>
              <p class="muted">{{ t('cv2_ok_body') }}</p>
              @if (s.validUntil) { <p class="small">{{ t('ver_valid_until', { date: day(s.validUntil) }) }}</p> }
              <div><a class="btn btn-primary" routerLink="/app/opportunities/new">{{ t('mo_new') }}</a></div>
            </section>
          }
          @case ('REJECTED') {
            <section class="sheet stack" id="cv2-rejected">
              <span class="tag bad">{{ t('ver_rej_tag') }}</span>
              <h2>{{ t('cv2_rej_title') }}</h2>
              <div class="alert error">
                <strong>{{ t('ver_rej_reason', { reason: reason(s) }) }}</strong>
                @if (s.decision?.note) { <p>{{ s.decision?.note }}</p> }
              </div>
              <p class="muted">{{ t('cv2_rej_fix') }}</p>
              <div><button type="button" class="btn btn-primary" id="cv2-restart" (click)="restart()" [disabled]="busy()">{{ t('ver_fix') }}</button></div>
            </section>
          }
          @default {
            <form class="sheet stack" id="cv2-details" [formGroup]="form" (ngSubmit)="saveDetails()" novalidate>
              <h2>{{ t('cv2_details_title') }}</h2>
              @for (f of fields; track f.name) {
                <div class="field">
                  <label [for]="'cv2-' + f.name">{{ t(f.label) }}</label>
                  <input [id]="'cv2-' + f.name" class="input" [formControlName]="f.name" [class.invalid]="!!errors()[f.name]" />
                  @if (f.hint) { <span class="hint">{{ t(f.hint) }}</span> }
                  @if (errors()[f.name]) { <span class="error-text" role="alert">{{ errors()[f.name] }}</span> }
                </div>
              }
              <div><button class="btn" type="submit" [disabled]="busy()">{{ t('cv2_save_details') }}</button></div>
            </form>

            @if (s.details) {
              <section class="sheet stack" id="cv2-docs">
                <h2>{{ t('cv2_docs_title') }}</h2>
                <label class="checkbox">
                  <input id="cv2-consent" type="checkbox" [checked]="consented()" [disabled]="consented() || busy()" (change)="accept()" />
                  <span>{{ t('ver_consent', { v: s.currentPrivacyVersion }) }}</span>
                </label>
                @if (!consented()) { <p class="small">{{ t('ver_consent_first') }}</p> }
                @for (kind of kinds; track kind) {
                  <div class="doc">
                    <div class="head">
                      <strong>{{ t(label(kind)) }}</strong>
                      @if (file(s, kind); as f) { <span class="tag ok">✓ {{ f.fileName }}</span> }
                    </div>
                    <p class="hint">{{ t(hint(kind)) }}</p>
                    <div class="row">
                      <label class="btn pick" [class.disabled]="!consented() || busy()">
                        {{ t(file(s, kind) ? 'ver_replace' : 'ver_pick') }}
                        <input type="file" class="sr-only" [id]="'cv2-file-' + kind" accept="image/jpeg,image/png,application/pdf"
                               [disabled]="!consented() || busy()" (change)="onFile(kind, $event)" />
                      </label>
                      @if (hasCamera) {
                        <button type="button" class="btn pick" [id]="'cv2-cam-' + kind" [disabled]="!consented() || busy()"
                                (click)="camera.set(kind)">{{ t('cam_open') }}</button>
                      }
                    </div>
                  </div>
                }
                <app-upload-progress [value]="progress()" [name]="sending()" />
                <div><button class="btn btn-primary" id="cv2-submit" type="button" [disabled]="!ready() || busy()" (click)="submit()">{{ t('ver_submit') }}</button></div>
              </section>
            }
          }
        }
      }
      @if (camera(); as shooting) {
        <app-camera-capture [title]="t(label(shooting))" (captured)="fromCamera(shooting, $event)" (closed)="camera.set(null)" />
      }
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 16px; }
    .lead { margin-bottom: 8px; }
    .doc { display: grid; gap: 6px; padding: 14px 0; border-top: 1px solid var(--rule); }
    .head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
    .pick { padding: 8px 14px; font-size: 13px; cursor: pointer; position: relative; }
    .pick.disabled { opacity: 0.5; cursor: not-allowed; }
    .pick:focus-within { outline: 3px solid #9db8ff; outline-offset: 2px; }
  `,
})
export class CompanyVerification implements OnInit {
  private readonly api = inject(CompanyVerificationApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly kinds = KINDS;
  protected readonly state = signal<CompanyVerificationState | null>(null);
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly errors = signal<Record<string, string>>({});
  protected readonly progress = signal<number | null>(null);
  protected readonly sending = signal('');
  protected readonly camera = signal<CompanyDocKind | null>(null);
  protected readonly hasCamera = !!navigator.mediaDevices?.getUserMedia;

  protected readonly fields = [
    { name: 'legalName', label: 'cv2_f_legal', hint: '' },
    { name: 'taxId', label: 'cv2_f_tax', hint: 'cv2_f_tax_hint' },
    { name: 'registryNumber', label: 'cv2_f_registry', hint: 'cv2_f_registry_hint' },
    { name: 'representativeName', label: 'cv2_f_rep', hint: 'cv2_f_rep_hint' },
  ] as const;

  protected readonly form = new FormGroup({
    legalName: new FormControl('', { nonNullable: true }),
    taxId: new FormControl('', { nonNullable: true }),
    registryNumber: new FormControl('', { nonNullable: true }),
    representativeName: new FormControl('', { nonNullable: true }),
  });

  protected readonly consented = computed(() => {
    const s = this.state();
    return !!s?.consent && s.consent.version === s.currentPrivacyVersion;
  });
  protected readonly ready = computed(() => {
    const s = this.state();
    return !!s && this.consented() && KINDS.every((k) => !!this.file(s, k));
  });

  async ngOnInit(): Promise<void> {
    await this.run(async () => this.take(await firstValueFrom(this.api.status())));
  }

  protected label(kind: CompanyDocKind): 'cv2_doc_REGISTRY_EXTRACT' | 'cv2_doc_REPRESENTATIVE_ID' {
    return `cv2_doc_${kind}` as const;
  }

  protected hint(kind: CompanyDocKind): 'cv2_doc_REGISTRY_EXTRACT_hint' | 'cv2_doc_REPRESENTATIVE_ID_hint' {
    return `cv2_doc_${kind}_hint` as const;
  }

  protected file(s: CompanyVerificationState, kind: CompanyDocKind) {
    return s.documents.find((d) => d.kind === kind);
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang(), { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
  }

  protected reason(s: CompanyVerificationState): string {
    const key = `cv2_reason_${s.decision?.reasonCode}`;
    return this.i18n.has(key) ? this.t(key) : (s.decision?.reasonCode ?? '');
  }

  protected saveDetails(): Promise<void> {
    this.errors.set({});
    return this.run(async () => this.take(await firstValueFrom(this.api.saveDetails(this.form.getRawValue()))));
  }

  protected accept(): Promise<void> {
    return this.run(async () => this.take(await firstValueFrom(this.api.acceptConsent(this.state()!.currentPrivacyVersion))));
  }

  protected onFile(kind: CompanyDocKind, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (file) void this.send(kind, file);
  }

  protected fromCamera(kind: CompanyDocKind, file: File): void {
    this.camera.set(null);
    void this.send(kind, file);
  }

  protected submit(): Promise<void> {
    return this.run(async () => this.take(await firstValueFrom(this.api.submit())));
  }

  protected restart(): Promise<void> {
    return this.run(async () => this.take(await firstValueFrom(this.api.restart())));
  }

  /** The browser checks size and type at once; the server has the last word (real type, sharpness, scan). */
  private async send(kind: CompanyDocKind, file: File): Promise<void> {
    if (!this.consented()) return;
    if (file.size > MAX_BYTES) return this.error.set(this.t('vf_FILE_TOO_LARGE'));
    if (!TYPES.includes(file.type)) return this.error.set(this.t('vf_FILE_TYPE'));
    this.sending.set(file.name);
    await this.run(async () => this.take(await followUpload(this.api.upload(kind, file), this.progress)));
  }

  private take(s: CompanyVerificationState): void {
    this.state.set(s);
    if (s.details && (s.status === 'DRAFT' || s.status === 'NOT_STARTED')) {
      this.form.patchValue(s.details, { emitEvent: false });
    }
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await work();
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.errors.set(this.fieldErrors(e));
      const hasFields = Object.keys(this.errors()).length > 0;
      this.error.set(hasFields && problemOf(e).code === 'VALIDATION_FAILED' ? '' : problem.message);
    } finally {
      this.busy.set(false);
    }
  }

  /** The server's codes (TAX_ID_FORMAT, TAX_ID_ALREADY_USED...) as sentences next to their field. */
  private fieldErrors(e: unknown): Record<string, string> {
    const out: Record<string, string> = {};
    for (const issue of problemOf(e).errors ?? []) {
      const key = `cv2_err_${issue.code}`;
      const generic = `vf_${issue.code}`;
      out[issue.field] = this.i18n.has(key) ? this.t(key) : this.i18n.has(generic) ? this.t(generic) : this.t('err_generic');
    }
    return out;
  }
}
