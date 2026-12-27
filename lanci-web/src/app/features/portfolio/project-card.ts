import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { Project } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';

/** One project: cover image, text, link and tags. Buttons go inside it (the owner's), or nothing (a visitor's). */
@Component({
  selector: 'app-project-card',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <article class="stack card">
      @if (project().images[0]; as cover) {
        <img class="cover" [src]="cover.url" [alt]="project().title" loading="lazy" />
      } @else {
        <div class="cover none" aria-hidden="true"></div>
      }
      @if (project().images.length > 1) {
        <div class="row thumbs">
          @for (image of project().images.slice(1); track image.id) {
            <img [src]="image.url" [alt]="project().title" loading="lazy" />
          }
        </div>
      }
      <h3>{{ project().title }}</h3>
      <p class="desc">{{ project().description }}</p>
      @if (project().link) {
        <a [href]="project().link" target="_blank" rel="noopener noreferrer">{{ t('pf_link') }}</a>
      }
      @if (project().links?.length) {
        <ul class="media">
          @for (l of project().links; track l.id) {
            <li><a [href]="l.url" target="_blank" rel="noopener noreferrer">{{ l.kind === 'VIDEO' ? '▶ ' + t('pj_kind_video') : t('pj_kind_link') }}</a></li>
          }
        </ul>
      }
      @if (project().tags.length) {
        <div class="row">@for (tag of project().tags; track tag) { <span class="tag">{{ tag }}</span> }</div>
      }
      <ng-content />
    </article>
  `,
  styles: `
    .card { padding: 0 0 22px; gap: 10px; align-content: start; border-bottom: 1px solid var(--rule); }
    .cover { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: 0; background: #eef0f7; }
    .cover.none { border: 1px dashed var(--rule); }
    .thumbs { gap: 8px; }
    .thumbs img { width: 56px; height: 56px; object-fit: cover; border-radius: var(--r-field); }
    .thumbs img { border-radius: 0; }
    h3 { font-weight: 500; font-size: 19px; }
    .media { list-style: none; margin: 0; padding: 0; display: flex; flex-wrap: wrap; gap: 6px 16px; font-size: 14px; }
    .desc { white-space: pre-line; color: var(--muted); font-size: 14px; }
  `,
})
export class ProjectCard {
  readonly project = input.required<Project>();
  protected readonly t = inject(I18n).t;
}
