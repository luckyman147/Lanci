import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AiApi } from '../../core/api/ai-api';
import { AiBrief, MarketType } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';
import { TYPE_LABEL } from '../home/sample-opportunities';

const TYPES = Object.keys(TYPE_LABEL).map((k) => k.toUpperCase()) as MarketType[];

/** AI-02: one sentence in, a brief and a fair budget range out, and one click to post it. */
@Component({
  selector: 'app-brief-helper',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet stack" aria-labelledby="brief-title">
      <h2 id="brief-title">{{ t('ai_brief_title') }}</h2>
      <p class="muted">{{ t('ai_brief_lead') }}</p>
      <form class="stack" [formGroup]="form" (ngSubmit)="make()" novalidate>
        <div class="field">
          <label for="idea">{{ t('ai_brief_idea') }}</label>
          <textarea id="idea" class="input" rows="3" formControlName="idea" maxlength="1000"></textarea>
        </div>
        <div class="two">
          <div class="field">
            <label for="kind">{{ t('ai_brief_type') }}</label>
            <select id="kind" class="input" formControlName="type">
              <option value="">–</option>
              @for (k of types; track k) { <option [value]="k">{{ t(typeLabel[k.toLowerCase()]) }}</option> }
            </select>
          </div>
          <div class="field">
            <label for="city">{{ t('ai_brief_city') }}</label>
            <input id="city" class="input" formControlName="city" />
          </div>
        </div>
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
        <div><button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t('ai_brief_make') }}</button></div>
      </form>
      @if (brief(); as b) {
        <article class="stack result" aria-live="polite">
          <h3>{{ b.title }}</h3>
          <p class="body">{{ b.description }}</p>
          <p><strong>{{ b.budget ? t('ai_brief_budget', { min: b.budget.min, max: b.budget.max, n: b.budget.basedOn }) : t('ai_brief_no_budget') }}</strong></p>
          <p class="small">{{ b.notice }}</p>
          <div><button type="button" class="btn btn-primary" (click)="use(b)">{{ t('ai_brief_use') }}</button></div>
        </article>
      }
    </section>
  `,
  styles: `
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; }
    .result { border-top: 1px solid var(--rule); padding-top: 16px; }
    .body { white-space: pre-line; }
    textarea { resize: vertical; }
    @media (max-width: 600px) { .two { grid-template-columns: 1fr; } }
  `,
})
export class BriefHelper {
  private readonly api = inject(AiApi);
  private readonly router = inject(Router);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly types = TYPES;
  protected readonly typeLabel = TYPE_LABEL as Record<string, keyof Dictionary>;
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly brief = signal<AiBrief | null>(null);
  protected readonly form = new FormGroup({
    idea: new FormControl('', { nonNullable: true }),
    type: new FormControl<MarketType | ''>('', { nonNullable: true }),
    city: new FormControl('', { nonNullable: true }),
  });

  protected async make(): Promise<void> {
    const { idea, type, city } = this.form.getRawValue();
    if (idea.trim().length < 3) return void this.error.set(this.t('ai_brief_short'));
    this.busy.set(true);
    this.error.set('');
    try {
      this.brief.set(await firstValueFrom(this.api.brief(idea.trim(), type, city.trim())));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }

  /** Opens the "post an opportunity" form already filled in; the business still reads and posts it. */
  protected async use(b: AiBrief): Promise<void> {
    const { type, city } = this.form.getRawValue();
    await this.router.navigateByUrl('/app/opportunities/new', {
      state: { brief: { title: b.title, description: b.description, type, city, budgetMin: b.budget?.min, budgetMax: b.budget?.max } },
    });
  }
}
