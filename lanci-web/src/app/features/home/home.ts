import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { I18n } from '../../core/i18n/i18n';
import { Opportunities } from './opportunities';
import { Faq } from './sections/faq';
import { FinalCta } from './sections/final-cta';
import { Reveal } from './sections/reveal';
import { Ticker } from './sections/ticker';
import { TwoSides } from './sections/two-sides';
import { VerificationStatement } from './sections/verification-statement';
import { WorkIndex } from './sections/work-index';
import { HeroStage } from './stage/hero-stage';

/** W01: the public home page. It opens with the 3D stage, then the real opportunities and the two ways in. */
@Component({
  selector: 'app-home',
  imports: [Opportunities, HeroStage, Ticker, WorkIndex, TwoSides, VerificationStatement, Faq, FinalCta, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main>
      <app-hero-stage />
      <app-ticker />
      <app-work-index />
      <app-opportunities />
      <app-two-sides />
      <app-verification-statement />

      <section id="how" class="sec how">
        <div class="page">
          <h2 appReveal>{{ t('how_title') }}</h2>
          <ol class="steps">
            @for (step of steps; track step.n) {
              <li [appReveal]="$index * 110">
                <span class="n" aria-hidden="true">{{ step.n }}</span>
                <h3>{{ t(step.title) }}</h3>
                <p class="muted">{{ t(step.body) }}</p>
              </li>
            }
          </ol>
          <p class="small">{{ t('home_point1') }}. {{ t('home_point2') }}. {{ t('home_point3') }}.</p>
        </div>
      </section>

      <app-faq />
      <app-final-cta />
    </main>
  `,
  styles: `
    .how { display: block; }
    .how .page { display: grid; gap: 28px; }
    .steps { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(3, 1fr); }
    .steps li { padding-inline: 28px; display: grid; gap: 6px; align-content: start; border-inline-start: 1px solid var(--rule); }
    .steps li:first-child { padding-inline-start: 0; border-inline-start: 0; }
    .n { font-family: var(--display); font-size: 44px; font-weight: 300; line-height: 1; color: var(--blue); margin-bottom: 8px; }
    @media (max-width: 800px) {
      .steps { grid-template-columns: 1fr; }
      .steps li { padding: 20px 0; border-inline-start: 0; border-top: 1px solid var(--rule); }
      .steps li:first-child { border-top: 0; padding-top: 0; }
    }
  `,
})
export class Home {
  protected readonly t = inject(I18n).t;
  protected readonly steps = [
    { n: 1, title: 'step1_title', body: 'step1_body' },
    { n: 2, title: 'step2_title', body: 'step2_body' },
    { n: 3, title: 'step3_title', body: 'step3_body' },
  ] as const;
}
