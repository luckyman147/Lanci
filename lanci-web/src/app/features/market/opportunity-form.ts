import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AiApi } from '../../core/api/ai-api';
import { MarketApi } from '../../core/api/market-api';
import { MarketMode, MarketType, OpportunityForm } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';
import { MODE_LABEL, OppType, TYPE_LABEL } from '../home/sample-opportunities';

const TYPES = Object.keys(TYPE_LABEL).map((k) => k.toUpperCase()) as MarketType[];
const MODES: MarketMode[] = ['REMOTE', 'ONSITE', 'HYBRID'];

/** O-01 (post) and O-02 (edit): one form for both. Problems are shown by the server next to their field. */
@Component({
  selector: 'app-opportunity-form',
  imports: [ReactiveFormsModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page narrow">
      <a routerLink="/app/opportunities" class="small">← {{ t('mo_title') }}</a>
      <h1>{{ t(id() ? 'of_title_edit' : 'of_title_new') }}</h1>
      <form class="sheet stack" [formGroup]="form" (ngSubmit)="save()" novalidate>
        <div class="field">
          <label for="title">{{ t('of_f_title') }}</label>
          <input id="title" class="input" formControlName="title" [class.invalid]="!!errors()['title']" />
          @if (errors()['title']) { <span class="error-text" role="alert">{{ errors()['title'] }}</span> }
        </div>
        <div class="field">
          <label for="description">{{ t('of_f_description') }}</label>
          <textarea id="description" class="input" rows="7" formControlName="description" [class.invalid]="!!errors()['description']"></textarea>
          @if (errors()['description']) { <span class="error-text" role="alert">{{ errors()['description'] }}</span> }
          <div class="ai-fill">
              <button type="button" class="btn btn-quiet" [disabled]="aiBusy()" (click)="writeWithAi()">{{ t(aiBusy() ? 'aif_busy' : 'aif_button') }}</button>
              @if (aiError()) { <span class="error-text" role="alert">{{ aiError() }}</span> }
              @else if (aiNote()) { <span class="small" role="status">{{ t('aif_check') }} {{ aiNote() }}</span> }
          </div>
        </div>
        <div class="two">
          <div class="field">
            <label for="type">{{ t('of_f_type') }}</label>
            <select id="type" class="input" formControlName="type" [class.invalid]="!!errors()['type']">
              <option value="" disabled>–</option>
              @for (k of types; track k) { <option [value]="k">{{ t(typeLabel[lower(k)]) }}</option> }
            </select>
            @if (errors()['type']) { <span class="error-text" role="alert">{{ errors()['type'] }}</span> }
          </div>
          <div class="field">
            <label for="mode">{{ t('of_f_mode') }}</label>
            <select id="mode" class="input" formControlName="mode" [class.invalid]="!!errors()['mode']">
              <option value="" disabled>–</option>
              @for (m of modes; track m) { <option [value]="m">{{ t(modeLabel[lower(m)]) }}</option> }
            </select>
            @if (errors()['mode']) { <span class="error-text" role="alert">{{ errors()['mode'] }}</span> }
          </div>
          <div class="field">
            <label for="city">{{ t('of_f_city') }}</label>
            <input id="city" class="input" formControlName="city" [class.invalid]="!!errors()['city']" />
            @if (errors()['city']) { <span class="error-text" role="alert">{{ errors()['city'] }}</span> }
          </div>
          <div class="field">
            <label for="deadline">{{ t('of_f_deadline') }}</label>
            <input id="deadline" type="date" class="input" formControlName="deadline" [class.invalid]="!!errors()['deadline']" />
            @if (errors()['deadline']) { <span class="error-text" role="alert">{{ errors()['deadline'] }}</span> }
          </div>
          <div class="field">
            <label for="budgetMin">{{ t('of_f_min') }}</label>
            <input id="budgetMin" type="number" min="0" class="input" formControlName="budgetMin" [class.invalid]="!!errors()['budgetMin']" />
            @if (errors()['budgetMin']) { <span class="error-text" role="alert">{{ errors()['budgetMin'] }}</span> }
          </div>
          <div class="field">
            <label for="budgetMax">{{ t('of_f_max') }}</label>
            <input id="budgetMax" type="number" min="0" class="input" formControlName="budgetMax" [class.invalid]="!!errors()['budgetMax']" />
            @if (errors()['budgetMax']) { <span class="error-text" role="alert">{{ errors()['budgetMax'] }}</span> }
          </div>
        </div>
        @if (message()) {
          <div class="alert error" role="alert">{{ message() }}
            @if (needCompany()) { <a routerLink="/app/company">{{ t('co_title') }}</a> }
            @if (needVerification()) { <a id="verify-link" routerLink="/app/company/verification">{{ t('mo_verify_link') }}</a> }</div>
        }
        <div><button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t(id() ? 'of_save_edit' : 'of_save_new') }}</button></div>
      </form>
    </main>
  `,
  styles: `
    .narrow { max-width: 760px; display: grid; gap: 14px; }
    .ai-fill { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 6px; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; }
    textarea { resize: vertical; }
    @media (max-width: 600px) { .two { grid-template-columns: 1fr; } }
  `,
})
export class OpportunityFormPage implements OnInit {
  readonly id = input<string | undefined>();

  private readonly api = inject(MarketApi);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly typeLabel: Record<string, keyof Dictionary> = TYPE_LABEL;
  protected readonly modeLabel = MODE_LABEL as Record<string, keyof Dictionary>;
  protected readonly types = TYPES;
  protected readonly modes = MODES;
  protected readonly busy = signal(false);
  private readonly ai = inject(AiApi);
  protected readonly aiBusy = signal(false);
  protected readonly aiError = signal('');
  protected readonly aiNote = signal('');
  protected readonly message = signal('');
  protected readonly needCompany = signal(false);
  protected readonly needVerification = signal(false);
  protected readonly errors = signal<Record<string, string>>({});

  protected readonly form = new FormGroup({
    title: new FormControl('', { nonNullable: true }),
    description: new FormControl('', { nonNullable: true }),
    type: new FormControl<MarketType | ''>('', { nonNullable: true }),
    mode: new FormControl<MarketMode | ''>('', { nonNullable: true }),
    city: new FormControl('', { nonNullable: true }),
    budgetMin: new FormControl<number | null>(null),
    budgetMax: new FormControl<number | null>(null),
    deadline: new FormControl('', { nonNullable: true }),
  });

  async ngOnInit(): Promise<void> {
    if (!this.id()) return this.prefill(history.state?.brief);
    try {
      const o = await firstValueFrom(this.api.one(this.id()!));
      this.form.patchValue({ ...o, budgetMin: o.budgetMin ?? null, budgetMax: o.budgetMax ?? null });
    } catch (e) {
      this.message.set(describe(e, this.i18n).message);
    }
  }

  private prefill(brief?: Partial<OpportunityForm>): void { // from the assistant's brief, still editable
    if (brief) this.form.patchValue({ ...brief, type: brief.type || '', budgetMin: brief.budgetMin ?? null, budgetMax: brief.budgetMax ?? null });
  }

  /** The title and description typed so far are the idea; the answer fills the title, description and budget. */
  protected async writeWithAi(): Promise<void> {
    const v = this.form.getRawValue();
    const idea = `${v.title} ${v.description}`.trim();
    if (idea.length < 3) return void this.aiError.set(this.t('aif_need'));
    this.aiBusy.set(true);
    this.aiError.set('');
    this.aiNote.set('');
    try {
      const b = await firstValueFrom(this.ai.brief(idea, v.type, v.city.trim()));
      this.form.patchValue({
        title: b.title, description: b.description,
        ...(b.budget && !v.budgetMin && !v.budgetMax && { budgetMin: b.budget.min, budgetMax: b.budget.max }),
      });
      this.aiNote.set(b.notice);
    } catch (e) {
      this.aiError.set(describe(e, this.i18n).message);
    } finally {
      this.aiBusy.set(false);
    }
  }

  protected lower(value: string): OppType {
    return value.toLowerCase() as OppType;
  }

  protected async save(): Promise<void> {
    this.busy.set(true);
    this.message.set('');
    this.errors.set({});
    try {
      const form = this.form.getRawValue() as OpportunityForm;
      await firstValueFrom(this.id() ? this.api.edit(this.id()!, form) : this.api.post(form));
      await this.router.navigateByUrl('/app/opportunities');
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.errors.set(problem.fields);
      this.needCompany.set(problemOf(e).code === 'COMPANY_REQUIRED');
      this.needVerification.set(problemOf(e).code === 'COMPANY_NOT_VERIFIED');
      this.message.set(Object.keys(problem.fields).length ? '' : problem.message);
    } finally {
      this.busy.set(false);
    }
  }
}
