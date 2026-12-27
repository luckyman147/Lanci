import { ChangeDetectionStrategy, Component, inject, input, model, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { ProjectLink } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { describe, problemOf } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

export const MAX_PROJECT_LINKS = 5;

/** Links and videos of a project (a page, a YouTube video): up to five, added and removed one by one. */
@Component({
  selector: 'app-project-links',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="stack" aria-labelledby="plk-title">
      <h3 id="plk-title">{{ t('pj_links_title') }}</h3>
      <p class="hint">{{ t('pj_links_hint') }}</p>
      @if (links().length) {
        <ul class="list" id="plk-list">
          @for (l of links(); track l.id) {
            <li>
              <span class="kind">{{ t(l.kind === 'VIDEO' ? 'pj_kind_video' : 'pj_kind_link') }}</span>
              <a [href]="l.url" target="_blank" rel="noopener noreferrer">{{ l.url }}</a>
              <button type="button" class="btn" (click)="remove(l)" [disabled]="busy()">{{ t('pl_remove') }}</button>
            </li>
          }
        </ul>
      }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (links().length < max) {
        <form class="stack" id="plk-form" [formGroup]="form" (ngSubmit)="add()" novalidate>
          <div class="grid">
            <div class="field">
              <label for="plk-kind">{{ t('pl_kind') }}</label>
              <select id="plk-kind" class="input" formControlName="kind">
                <option value="LINK">{{ t('pj_kind_link') }}</option>
                <option value="VIDEO">{{ t('pj_kind_video') }}</option>
              </select>
            </div>
            <div class="field">
              <label for="plk-url">{{ t('pl_url') }}</label>
              <input id="plk-url" class="input" formControlName="url" placeholder="https://" inputmode="url" maxlength="200"
                     [class.invalid]="!!urlError()" />
              @if (urlError()) { <span class="error-text" role="alert">{{ urlError() }}</span> }
            </div>
          </div>
          <div><button class="btn" type="submit" [disabled]="busy()">{{ t('pl_add') }}</button></div>
        </form>
      }
    </section>
  `,
  styles: `
    .list { list-style: none; margin: 0; padding: 0; display: grid; gap: 4px; }
    .list li { display: flex; align-items: center; gap: 10px; padding: 8px 0; border-bottom: 1px solid var(--rule); }
    .list a { flex: 1; min-width: 0; word-break: break-all; font-size: 14px; }
    .list .btn { padding: 6px 12px; font-size: 12.5px; }
    .kind { font-size: 12px; font-weight: 600; color: var(--muted); min-width: 56px; }
    .grid { display: grid; grid-template-columns: 120px 1fr; gap: 12px; }
  `,
})
export class ProjectLinks {
  readonly projectId = input.required<string>();
  readonly links = model<ProjectLink[]>([]);

  private readonly api = inject(PortfolioApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly max = MAX_PROJECT_LINKS;
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly urlError = signal('');

  protected readonly form = new FormGroup({
    kind: new FormControl<ProjectLink['kind']>('LINK', { nonNullable: true }),
    url: new FormControl('', { nonNullable: true }),
  });

  protected async add(): Promise<void> {
    this.error.set('');
    this.urlError.set('');
    const { kind, url } = this.form.getRawValue();
    if (!url.trim()) {
      this.urlError.set(this.t('vf_LINK_FORMAT'));
      return;
    }
    this.busy.set(true);
    try {
      const added = await firstValueFrom(this.api.addProjectLink(this.projectId(), kind, url.trim()));
      this.links.update((list) => [...list, added]);
      this.form.patchValue({ url: '' });
    } catch (e) {
      const problem = problemOf(e);
      if (problem.errors?.some((x) => x.code === 'DUPLICATE')) {
        this.urlError.set(this.t('pl_duplicate'));
      } else if (problem.errors?.length) {
        this.urlError.set(describe(e, this.i18n).fields['url'] ?? describe(e, this.i18n).message);
      } else {
        this.error.set(describe(e, this.i18n).message);
      }
    } finally {
      this.busy.set(false);
    }
  }

  protected async remove(link: ProjectLink): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await firstValueFrom(this.api.removeProjectLink(this.projectId(), link.id));
      this.links.update((list) => list.filter((l) => l.id !== link.id));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
