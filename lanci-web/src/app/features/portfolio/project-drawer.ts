import { AfterViewInit, ChangeDetectionStrategy, Component, ElementRef, OnInit, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { Project, ProjectForm } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { AiFillButton } from '../../shared/ai-fill-button';
import { ProjectImages } from './project-images';
import { ProjectLinks } from './project-links';

/**
 * PF-01 (add) and PF-02 (edit): the project form in a side panel over the portfolio, so the list stays in view.
 * Images are added once the project exists: after saving a new project the panel stays open for them.
 */
@Component({
  selector: 'app-project-drawer',
  imports: [ReactiveFormsModule, ProjectImages, ProjectLinks, AiFillButton],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:keydown.escape)': 'close()' },
  template: `
    <div class="backdrop" (click)="close()"></div>
    <aside class="drawer" role="dialog" aria-modal="true" [attr.aria-label]="t(current() ? 'pf_edit_title' : 'pf_new_title')">
      <header class="head">
        <h2>{{ t(current() ? 'pf_edit_title' : 'pf_new_title') }}</h2>
        <button type="button" class="x" id="drawer-close" [attr.aria-label]="t('mo_close')" (click)="close()">×</button>
      </header>
      <div class="body">
        <form class="stack" [formGroup]="form" (ngSubmit)="save()" novalidate>
          <div class="field">
            <label for="title">{{ t('pf_f_title') }}</label>
            <input id="title" class="input" formControlName="title" [class.invalid]="!!errors()['title']" />
            @if (errors()['title']) { <span class="error-text" role="alert">{{ errors()['title'] }}</span> }
          </div>
          <div class="field">
            <label for="description">{{ t('pf_f_description') }}</label>
            <textarea id="description" class="input" rows="6" formControlName="description" [class.invalid]="!!errors()['description']"></textarea>
            <app-ai-fill-button form="PROJECT_DESCRIPTION" [facts]="projectFacts" (drafted)="form.controls.description.setValue($event)" />
            @if (errors()['description']) { <span class="error-text" role="alert">{{ errors()['description'] }}</span> }
          </div>
          <div class="field">
            <label for="link">{{ t('pf_f_link') }}</label>
            <input id="link" class="input" formControlName="link" placeholder="https://" [class.invalid]="!!errors()['link']" />
            @if (errors()['link']) { <span class="error-text" role="alert">{{ errors()['link'] }}</span> }
          </div>
          <div class="field">
            <label for="tags">{{ t('pf_f_tags') }}</label>
            <input id="tags" class="input" formControlName="tags" [class.invalid]="!!errors()['tags']" />
            <span class="hint">{{ t('pf_f_tags_hint') }}</span>
            @if (errors()['tags']) { <span class="error-text" role="alert">{{ errors()['tags'] }}</span> }
          </div>
          @if (!current()) {
            <label class="checkbox"><input type="checkbox" formControlName="visible" />{{ t('pf_f_visible') }}</label>
          }
          @if (message()) { <div class="alert error" role="alert">{{ message() }}</div> }
          @if (saved()) { <div class="alert ok" role="status">{{ t('pf_saved') }}</div> }
          <div><button class="btn btn-primary" type="submit" [disabled]="busy()">{{ t(current() ? 'pf_save_edit' : 'pf_save_new') }}</button></div>
        </form>

        @if (current()) {
          <app-project-images [projectId]="current()!" [(images)]="images" />
          <app-project-links [projectId]="current()!" [(links)]="links" />
        }
      </div>
    </aside>
  `,
  styles: `
    :host { position: fixed; inset: 0; z-index: 1000; }
    .backdrop { position: absolute; inset: 0; background: rgba(11, 16, 48, 0.45); }
    .drawer { position: absolute; inset-block: 0; inset-inline-end: 0; width: min(520px, 100vw); background: #fff;
      display: flex; flex-direction: column; box-shadow: -8px 0 32px rgba(11, 16, 48, 0.2); animation: slide 0.2s ease-out; }
    .head { display: flex; align-items: center; justify-content: space-between; padding: 20px 24px; border-bottom: 1px solid var(--rule); }
    .head h2 { margin: 0; }
    .x { border: 0; background: none; font-size: 28px; line-height: 1; cursor: pointer; color: var(--muted); padding: 0 6px; }
    .body { padding: 24px; overflow-y: auto; display: grid; gap: 24px; align-content: start; flex: 1; }
    textarea { resize: vertical; }
    @keyframes slide { from { transform: translateX(32px); opacity: 0; } to { transform: none; opacity: 1; } }
    :host-context([dir='rtl']) .drawer { box-shadow: 8px 0 32px rgba(11, 16, 48, 0.2); }
    @media (prefers-reduced-motion: reduce) { .drawer { animation: none; } }
  `,
})
export class ProjectDrawer implements OnInit, AfterViewInit {
  /** Present when editing an existing project. */
  readonly id = input<string | undefined>();
  /** The panel was closed (by the cross, the backdrop or Escape). */
  readonly closed = output<void>();
  /** A project was saved: the list behind the panel should be reloaded. */
  readonly changed = output<void>();

  private readonly api = inject(PortfolioApi);
  private readonly i18n = inject(I18n);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly t = this.i18n.t;
  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly message = signal('');
  protected readonly errors = signal<Record<string, string>>({});
  protected readonly images = signal<Project['images']>([]);
  protected readonly links = signal<Project['links']>([]);
  /** The project being edited: the one given, or the one just created. */
  protected readonly current = signal<string | undefined>(undefined);

  /** What the assistant starts from: the title, the tags and whatever is already written. */
  protected readonly projectFacts = (): Record<string, string> => {
    const v = this.form.getRawValue();
    return { title: v.title, tags: v.tags, link: v.link, notes: v.description };
  };

  protected readonly form = new FormGroup({
    title: new FormControl('', { nonNullable: true }),
    description: new FormControl('', { nonNullable: true }),
    link: new FormControl('', { nonNullable: true }),
    tags: new FormControl('', { nonNullable: true }),
    visible: new FormControl(true, { nonNullable: true }),
  });

  async ngOnInit(): Promise<void> {
    this.current.set(this.id());
    if (!this.id()) return;
    try {
      const project = (await firstValueFrom(this.api.mine())).find((p) => p.id === this.id());
      if (!project) throw { status: 404, error: { code: 'NOT_FOUND' } };
      this.form.patchValue({ ...project, link: project.link ?? '', tags: project.tags.join(', ') });
      this.images.set(project.images);
      this.links.set(project.links ?? []);
    } catch (e) {
      this.message.set(describe(e, this.i18n).message);
    }
  }

  ngAfterViewInit(): void {
    this.host.nativeElement.querySelector<HTMLInputElement>('#title')?.focus();
  }

  protected close(): void {
    this.closed.emit();
  }

  protected async save(): Promise<void> {
    this.busy.set(true);
    this.saved.set(false);
    this.message.set('');
    this.errors.set({});
    try {
      const form = this.form.getRawValue() as ProjectForm;
      if (this.current()) {
        await firstValueFrom(this.api.edit(this.current()!, form));
      } else {
        const created = await firstValueFrom(this.api.create(form));
        this.current.set(created.id); // next: add the images, in the same panel
        this.images.set(created.images);
        this.links.set(created.links ?? []);
      }
      this.saved.set(true);
      this.changed.emit();
    } catch (e) {
      const problem = describe(e, this.i18n);
      this.errors.set(problem.fields);
      this.message.set(Object.keys(problem.fields).length ? '' : problem.message);
    } finally {
      this.busy.set(false);
    }
  }
}
