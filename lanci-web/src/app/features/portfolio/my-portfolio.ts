import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Project } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { CvPanel } from './cv-panel';
import { ProjectCard } from './project-card';
import { ProjectDrawer } from './project-drawer';

/** PF-01, PF-02: my projects, with show or hide, edit and delete. */
@Component({
  selector: 'app-my-portfolio',
  imports: [ProjectCard, CvPanel, ProjectDrawer],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <div class="row top">
        <h1>{{ t('pf_title') }}</h1>
        <button type="button" class="btn btn-primary" id="pf-new" (click)="drawer.set({})">{{ t('pf_new') }}</button>
      </div>
      <p class="muted lead">{{ t('pf_lead') }}</p>
      <app-cv-panel class="cv" />
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (items(); as list) {
        @if (list.length === 0) { <div class="sheet"><p class="muted">{{ t('pf_empty') }}</p></div> }
        <ul class="grid">
          @for (p of list; track p.id) {
            <li>
              <app-project-card [project]="p">
                <div><span class="tag" [class.ok]="p.visible">{{ t(p.visible ? 'pf_visible' : 'pf_hidden') }}</span></div>
                <div class="row actions">
                  <button type="button" class="btn" (click)="toggle(p)">{{ t(p.visible ? 'pf_hide' : 'pf_show') }}</button>
                  <button type="button" class="btn" (click)="drawer.set({ id: p.id })">{{ t('pf_edit') }}</button>
                  <button type="button" class="btn" (click)="remove(p)">{{ t('pf_delete') }}</button>
                </div>
              </app-project-card>
            </li>
          }
        </ul>
      }
      @if (drawer(); as d) {
        <app-project-drawer [id]="d.id" (closed)="drawer.set(null)" (changed)="reload()" />
      }
    </main>
  `,
  styles: `
    .top { justify-content: space-between; }
    .lead { margin: 4px 0 20px; }
    .cv { display: block; margin-bottom: 32px; max-width: 620px; }
    .grid { list-style: none; margin: 0; padding: 0; display: grid; gap: 36px 28px; grid-template-columns: repeat(2, minmax(0, 1fr)); }
    @media (max-width: 700px) { .grid { grid-template-columns: 1fr; } }
    .actions .btn { padding: 8px 14px; font-size: 13px; }
  `,
})
export class MyPortfolio implements OnInit {
  private readonly api = inject(PortfolioApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<Project[] | null>(null);
  protected readonly error = signal('');
  /** The side panel: a new project ({}) or the one being edited. */
  protected readonly drawer = signal<{ id?: string } | null>(null);

  async ngOnInit(): Promise<void> {
    await this.run(async () => this.items.set(await firstValueFrom(this.api.mine())));
  }

  protected async reload(): Promise<void> {
    await this.run(async () => this.items.set(await firstValueFrom(this.api.mine())));
  }

  protected async toggle(p: Project): Promise<void> {
    await this.run(async () => {
      const updated = await firstValueFrom(this.api.setVisible(p.id, !p.visible));
      this.items.update((list) => list?.map((x) => (x.id === p.id ? updated : x)) ?? null);
    });
  }

  protected async remove(p: Project): Promise<void> {
    if (!confirm(this.t('pf_confirm_delete'))) return;
    await this.run(async () => {
      await firstValueFrom(this.api.remove(p.id));
      this.items.update((list) => list?.filter((x) => x.id !== p.id) ?? null);
    });
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.error.set('');
    try {
      await work();
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }
}
