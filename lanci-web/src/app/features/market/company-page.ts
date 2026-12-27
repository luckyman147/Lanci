import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../core/api/market-api';
import { Company } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { AiFillButton } from '../../shared/ai-fill-button';

/** B-01: the business's company page, which students see on every opportunity. */
@Component({
  selector: 'app-company-page',
  imports: [ReactiveFormsModule, RouterLink, AiFillButton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <h1>{{ t('co_title') }}</h1>
      @if (company()) {
        <p class="status" id="co-status">
          @if (company()?.verified) { <span class="verified">✓ {{ t('opp_verified_company') }}</span> }
          @else { {{ t('co_not_verified') }} <a routerLink="/app/company/verification">{{ t('mo_verify_link') }}</a> }
        </p>
      }
      <p class="muted">{{ t('co_lead') }}</p>
      <form class="sheet stack" [formGroup]="form" (ngSubmit)="save()" novalidate>
        @for (f of fields; track f.name) {
          <div class="field">
            <label [for]="f.name">{{ t(f.label) }}</label>
            @if (f.name === 'description') {
              <textarea [id]="f.name" class="input" rows="5" [formControlName]="f.name" [class.invalid]="!!errors()[f.name]"></textarea>
              <app-ai-fill-button form="COMPANY_DESCRIPTION" [facts]="companyFacts" (drafted)="form.controls.description.setValue($event)" />
            } @else {
              <input [id]="f.name" class="input" [formControlName]="f.name" [class.invalid]="!!errors()[f.name]" />
            }
            @if (errors()[f.name]) { <span class="error-text" role="alert">{{ errors()[f.name] }}</span> }
          </div>
        }
        @if (message()) { <div class="alert error" role="alert">{{ message() }}</div> }
        @if (saved()) {
          <div class="alert ok" role="status">{{ t('co_saved') }}
            <a routerLink="/app/opportunities/new">{{ t('co_next') }}</a></div>
        }
        <div><button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('co_save') }}</button></div>
      </form>
    </main>
  `,
  styles: `.narrow { max-width: 680px; display: grid; gap: 14px; } textarea { resize: vertical; }
    .status { font-size: 14px; } .verified { color: #0e6a43; font-weight: 600; }`,
})
export class CompanyPage implements OnInit {
  private readonly api = inject(MarketApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly company = signal<Company | null>(null);
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly message = signal('');
  protected readonly errors = signal<Record<string, string>>({});

  protected readonly fields = [
    { name: 'name', label: 'co_name' }, { name: 'sector', label: 'co_sector' }, { name: 'city', label: 'co_city' },
    { name: 'description', label: 'co_description' }, { name: 'website', label: 'co_website' },
  ] as const;

  protected readonly companyFacts = (): Record<string, string> => {
    const v = this.form.getRawValue();
    return { name: v.name, sector: v.sector, city: v.city, notes: v.description };
  };

  protected readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    sector: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    city: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    description: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    website: new FormControl('', { nonNullable: true }),
  });

  async ngOnInit(): Promise<void> {
    try {
      const company = await firstValueFrom(this.api.company());
      this.company.set(company);
      this.form.patchValue({ ...company, website: company.website ?? '' });
    } catch (e) {
      // a business without a page yet gets an empty form; anything else is worth saying
      if (problemOf(e).status !== 404) this.message.set(describe(e, this.i18n).message);
    }
  }

  protected async save(): Promise<void> {
    this.busy.set(true);
    this.saved.set(false);
    this.message.set('');
    this.errors.set({});
    try {
      await firstValueFrom(this.api.saveCompany(this.form.getRawValue() as Company));
      this.saved.set(true);
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.errors.set(problem.fields);
      this.message.set(Object.keys(problem.fields).length ? '' : problem.message);
    } finally {
      this.busy.set(false);
    }
  }
}
