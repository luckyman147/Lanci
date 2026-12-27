import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { ListsApi } from '../../core/api/lists-api';
import { VerificationDetails } from '../../core/api/models';
import { Dictionary } from '../../core/i18n/fr';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n } from '../../core/i18n/i18n';
import { VerificationSteps } from './steps';
import { VerificationStore } from './verification-store';

const SCHOOLS = ['ISTICOM Sousse', 'ESPRIT Tunis', 'ISG Sousse', 'FST Tunis', 'ISET Sfax', 'IHEC Carthage',
  'ENIT Tunis', 'INSAT Tunis', 'Université de Sousse', 'Université de Sfax', 'Université de Monastir'];
const FIELDS = ['Computer science', 'Business management', 'Marketing', 'Design and communication',
  'Engineering', 'Languages', 'Law'];

interface Field {
  name: keyof VerificationDetails;
  label: keyof Dictionary;
  type: string;
  hint?: keyof Dictionary;
  list?: string;
  inputmode?: string;
  max?: number;
}

/** W04: step 1 of 3. Each field is checked by the server and the problem shows next to the field. */
@Component({
  selector: 'app-verification-details',
  imports: [ReactiveFormsModule, VerificationSteps],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="top">
        <div>
          <h1>{{ t('ver_title') }}</h1>
          <p class="muted">{{ t('ver_lead') }}</p>
        </div>
        <app-verification-steps [current]="1" />
      </div>

      <div class="layout">
        <form class="sheet stack" [formGroup]="form" (ngSubmit)="continue()" novalidate>
          <h2>{{ t('ver_details_title') }}</h2>
          <div class="grid">
            @for (f of fields; track f.name) {
              <div class="field">
                <label [for]="f.name">{{ t(f.label) }}</label>
                @if (f.name === 'academicYear') {
                  <select [id]="f.name" class="input" [formControlName]="f.name" [class.invalid]="!!errors()[f.name]">
                    @for (y of years; track y) { <option [value]="y">{{ y }}</option> }
                  </select>
                } @else {
                  <input [id]="f.name" class="input" [type]="f.type" [formControlName]="f.name"
                         [attr.list]="f.list ?? null" [attr.inputmode]="f.inputmode ?? null" [attr.maxlength]="f.max ?? null"
                         [attr.placeholder]="f.list ? t(f.list === 'schools' ? 'ver_pick_school' : 'ver_pick_field') : null"
                         [class.invalid]="!!errors()[f.name]" [attr.aria-invalid]="!!errors()[f.name]"
                         (input)="clear(f.name)" />
                }
                @if (errors()[f.name]) { <span class="error-text" role="alert">{{ errors()[f.name] }}</span> }
                @else if (f.hint) { <span class="hint">{{ t(f.hint) }}</span> }
              </div>
            }
          </div>
          <datalist id="schools">@for (s of schools(); track s) { <option [value]="s"></option> }</datalist>
          <datalist id="fields">@for (s of studyFields(); track s) { <option [value]="s"></option> }</datalist>

          @if (message()) { <div class="alert error" role="alert">{{ message() }}</div> }
          <div class="foot">
            <span class="small">{{ saved() ? t('ver_saved') : '' }}</span>
            <button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('ver_continue') }}</button>
          </div>
        </form>

        <aside class="stack side">
          <div class="sheet stack">
            <h3>{{ t('ver_need_title') }}</h3>
            <ul class="need">
              <li>{{ t('ver_need_1') }}</li><li>{{ t('ver_need_2') }}</li><li>{{ t('ver_need_3') }}</li>
            </ul>
          </div>
          <div class="alert warn">
            <strong>{{ t('ver_privacy_title') }}</strong>
            <p>{{ t('ver_privacy_body') }}</p>
          </div>
        </aside>
      </div>
    </main>
  `,
  styles: `
    .top { display: flex; justify-content: space-between; align-items: end; gap: 24px; flex-wrap: wrap; margin-bottom: 24px; }
    .top h1 { font-size: 34px; margin-bottom: 6px; }
    .layout { display: grid; grid-template-columns: 1fr 300px; gap: 24px; align-items: start; }
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 18px 20px; align-items: start; }
    .foot { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
    .need { margin: 0; padding-inline-start: 18px; display: grid; gap: 6px; color: var(--muted); }
    .side p { margin-top: 4px; }
    @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
    @media (max-width: 560px) { .grid { grid-template-columns: 1fr; } }
  `,
})
export class VerificationDetailsPage implements OnInit {
  private readonly store = inject(VerificationStore);
  private readonly router = inject(Router);
  private readonly user = inject(AuthStore).user;
  private readonly i18n = inject(I18n);
  private readonly lists = inject(ListsApi);
  protected readonly t = this.i18n.t;

  /** The built-in values until the managed lists arrive (and when they cannot). */
  protected readonly schools = signal<string[]>(SCHOOLS);
  protected readonly studyFields = signal<string[]>(FIELDS);
  protected readonly years = this.academicYears();
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly message = signal('');
  protected readonly errors = signal<Record<string, string>>({});

  protected readonly fields: Field[] = [
    { name: 'fullName', label: 'ver_f_fullName', type: 'text' },
    { name: 'cin', label: 'ver_f_cin', type: 'text', hint: 'ver_h_cin', inputmode: 'numeric', max: 8 },
    { name: 'birthDate', label: 'ver_f_birth', type: 'date' },
    { name: 'phone', label: 'ver_f_phone', type: 'tel' },
    { name: 'school', label: 'ver_f_school', type: 'text', list: 'schools' },
    { name: 'fieldOfStudy', label: 'ver_f_field', type: 'text', list: 'fields' },
    { name: 'studentNumber', label: 'ver_f_number', type: 'text' },
    { name: 'academicYear', label: 'ver_f_year', type: 'select' },
    { name: 'cardExpiry', label: 'ver_f_expiry', type: 'date' },
  ];

  protected readonly form = new FormGroup(Object.fromEntries(this.fields.map((f) =>
    [f.name, new FormControl('', { nonNullable: true, validators: [Validators.required] })])) as
    Record<keyof VerificationDetails, FormControl<string>>);

  async ngOnInit(): Promise<void> {
    void this.loadLists();
    const state = await this.store.load();
    if (state.status !== 'NOT_STARTED' && state.status !== 'DRAFT') {
      await this.router.navigateByUrl('/app/verification');
      return;
    }
    const profile = this.user()?.profile;
    const known = state.details;
    this.form.patchValue({
      fullName: known?.fullName ?? (profile ? `${profile.firstName} ${profile.lastName}` : ''),
      cin: known?.cin ?? '', birthDate: known?.birthDate ?? '', phone: known?.phone ?? '',
      school: known?.school ?? '', fieldOfStudy: known?.fieldOfStudy ?? '',
      studentNumber: known?.studentNumber ?? '', academicYear: known?.academicYear ?? this.years[0],
      cardExpiry: known?.cardExpiry ?? '',
    });
  }

  /** What staff chose to offer; a failure or an empty list keeps the built-in values. */
  private async loadLists(): Promise<void> {
    const [schools, fields] = await Promise.all([
      firstValueFrom(this.lists.list('schools')).catch(() => []),
      firstValueFrom(this.lists.list('fields')).catch(() => []),
    ]);
    if (schools.length) this.schools.set(schools);
    if (fields.length) this.studyFields.set(fields);
  }

  protected clear(name: string): void {
    if (this.errors()[name]) {
      this.errors.update(({ [name]: _gone, ...rest }) => rest);
    }
    this.saved.set(false);
  }

  protected async continue(): Promise<void> {
    this.message.set('');
    const empty: Record<string, string> = {};
    for (const [name, control] of Object.entries(this.form.controls)) {
      if (!control.value.trim()) empty[name] = this.t('vf_REQUIRED');
    }
    if (!/^\d{8}$/.test(this.form.controls.cin.value) && !empty['cin']) empty['cin'] = this.t('vf_CIN_FORMAT');
    this.errors.set(empty);
    if (Object.keys(empty).length > 0) return;

    this.busy.set(true);
    try {
      await this.store.saveDetails(this.form.getRawValue() as VerificationDetails);
      this.saved.set(true);
      await this.router.navigateByUrl('/app/verification/documents');
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.errors.set(problem.fields);
      this.message.set(Object.keys(problem.fields).length > 0 ? '' : problem.message);
    } finally {
      this.busy.set(false);
    }
  }

  /** The current academic year starts in September; last year's is offered too so the check can say no. */
  private academicYears(): string[] {
    const now = new Date();
    const start = now.getMonth() >= 8 ? now.getFullYear() : now.getFullYear() - 1;
    return [`${start}/${start + 1}`, `${start - 1}/${start}`];
  }
}
