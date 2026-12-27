import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { Reviews } from '../../core/api/models';
import { I18n } from '../../core/i18n/i18n';

/** The public reviews of a student or a company: the average, the count and what people wrote. Nothing when none. */
@Component({
  selector: 'app-reviews-section',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (reviews(); as r) {
      @if (r.count > 0) {
        <section class="reviews stack" aria-labelledby="rev-title">
          <h2 id="rev-title">{{ t('rev_title') }}</h2>
          <p><span class="stars" aria-hidden="true">★</span> <strong>{{ r.average }}</strong>
            <span class="muted"> · {{ t(r.count === 1 ? 'rev_count_one' : 'rev_count', { n: r.count }) }}</span></p>
          <ul class="rlist">
            @for (x of r.items; track $index) {
              <li class="sheet">
                <p><span class="stars" [attr.aria-label]="t('job_stars', { n: x.stars })">{{ '★'.repeat(x.stars) }}{{ '☆'.repeat(5 - x.stars) }}</span>
                  <span class="small muted"> {{ x.authorName }} · {{ x.opportunityTitle }}</span></p>
                @if (x.comment) { <p>{{ x.comment }}</p> }
              </li>
            }
          </ul>
        </section>
      }
    }
  `,
  styles: `
    .reviews { max-width: 760px; }
    .rlist { list-style: none; margin: 0; padding: 0; display: grid; gap: 10px; }
    .stars { letter-spacing: 2px; color: #f2a93b; }
  `,
})
export class ReviewsSection {
  readonly reviews = input<Reviews | null>(null);
  protected readonly t = inject(I18n).t;
}
