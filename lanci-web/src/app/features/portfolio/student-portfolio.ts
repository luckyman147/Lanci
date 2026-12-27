import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { JobApi } from '../../core/api/job-api';
import { ProfileLink, Project, Reviews } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';
import { ReviewsSection } from '../reviews/reviews-section';
import { ProjectCard } from './project-card';

/** What a signed-in visitor, for example a business reading an application, sees: Visible projects only. */
@Component({
  selector: 'app-student-portfolio',
  imports: [ProjectCard, ReviewsSection],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <button type="button" class="btn back" (click)="back()">← {{ t('pf_back') }}</button>
      <h1>{{ t('pf_public_title') }}</h1>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (links().length) {
        <ul class="links" id="public-links">
          @for (l of links(); track l.id) {
            <li><a [href]="l.url" target="_blank" rel="noopener noreferrer">{{ l.label || l.url }}</a></li>
          }
        </ul>
      }
      @if (items(); as list) {
        @if (list.length === 0) { <div class="sheet"><p class="muted">{{ t('pf_public_empty') }}</p></div> }
        <ul class="grid">
          @for (p of list; track p.id) { <li><app-project-card [project]="p" /></li> }
        </ul>
      }
      <app-reviews-section class="reviews" [reviews]="reviews()" />
    </main>
  `,
  styles: `
    .back { margin-bottom: 14px; padding: 8px 14px; font-size: 13px; }
    h1 { margin-bottom: 20px; }
    .links { list-style: none; margin: 0 0 24px; padding: 0; display: flex; flex-wrap: wrap; gap: 8px 20px; }
    .links a { word-break: break-all; }
    .reviews { display: block; margin-top: 36px; }
    .grid { list-style: none; margin: 0; padding: 0; display: grid; gap: 36px 28px;
      grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); }
  `,
})
export class StudentPortfolio implements OnInit {
  /** The route parameter, bound as an input. */
  readonly studentId = input.required<string>();

  private readonly api = inject(PortfolioApi);
  private readonly jobs = inject(JobApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly items = signal<Project[] | null>(null);
  protected readonly error = signal('');
  protected readonly links = signal<ProfileLink[]>([]);
  protected readonly reviews = signal<Reviews | null>(null);

  async ngOnInit(): Promise<void> {
    try {
      this.items.set(await firstValueFrom(this.api.ofStudent(this.studentId())));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
    // the links are a complement too
    this.links.set(await firstValueFrom(this.api.linksOf(this.studentId())).catch(() => []));
    // the reviews are a complement: the portfolio shows even if they cannot be loaded
    this.reviews.set(await firstValueFrom(this.jobs.studentReviews(this.studentId())).catch(() => null));
  }

  protected back(): void {
    history.back();
  }
}
