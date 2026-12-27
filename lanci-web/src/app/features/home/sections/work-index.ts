import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { MarketApi } from '../../../core/api/market-api';
import { MarketType } from '../../../core/api/models';
import { Dictionary } from '../../../core/i18n/fr';
import { I18n } from '../../../core/i18n/i18n';
import { Reveal } from './reveal';

const KINDS: { type: MarketType; label: keyof Dictionary; desc: keyof Dictionary }[] = [
  { type: 'LOGO', label: 'type_logo', desc: 'cat_logo_d' },
  { type: 'SOCIAL', label: 'type_social', desc: 'cat_social_d' },
  { type: 'WEB', label: 'type_web', desc: 'cat_web_d' },
  { type: 'PHOTO', label: 'type_photo', desc: 'cat_photo_d' },
  { type: 'PRINT', label: 'type_print', desc: 'cat_print_d' },
  { type: 'VIDEO', label: 'type_video', desc: 'cat_video_d' },
];

/**
 * The six kinds of work as a plain index, like the contents of a catalogue. Each row opens the board on that kind and
 * shows how many listings are open right now, asked of the marketplace (no number is shown if it cannot answer).
 */
@Component({
  selector: 'app-work-index',
  imports: [RouterLink, Reveal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sec">
      <div class="page">
        <div class="intro" appReveal>
          <h2>{{ t('wi_title') }}</h2>
          <p class="lead">{{ t('wi_lead') }}</p>
        </div>
        <ul class="index">
          @for (k of kinds; track k.type) {
            <li>
              <a [routerLink]="['/opportunities']" [queryParams]="{ type: k.type }">
                <span class="name">{{ t(k.label) }}</span>
                <span class="what">{{ t(k.desc) }}</span>
                <span class="open">
                  @if (counts()[k.type] !== undefined) { {{ t('wi_open', { n: counts()[k.type]! }) }} }
                  <span class="arrow" aria-hidden="true">→</span>
                </span>
              </a>
            </li>
          }
        </ul>
      </div>
    </section>
  `,
  styles: `
    :host { display: block; background: var(--paper); }
    .intro { display: grid; gap: 4px; margin-bottom: 40px; }
    .index { list-style: none; margin: 0; padding: 0; border-bottom: 1px solid var(--ink); }
    .index li { border-top: 1px solid var(--ink); }
    a { display: grid; grid-template-columns: minmax(150px, 1fr) 2fr auto; align-items: baseline; gap: 24px; padding: 22px 8px; color: var(--ink);
      text-decoration: none; transition: background 0.25s ease, padding 0.25s ease; }
    a:hover, a:focus-visible { background: #fff; padding-inline: 20px; }
    .name { font: 600 clamp(28px, 3.6vw, 44px) / 1 var(--display); letter-spacing: -0.01em; }
    .what { color: var(--muted); font-size: 15px; }
    .open { justify-self: end; font-size: 14px; font-variant-numeric: tabular-nums; white-space: nowrap; }
    .arrow { display: inline-block; margin-inline-start: 10px; color: var(--blue); transition: transform 0.25s ease; }
    a:hover .arrow { transform: translateX(6px); }
    :host-context([dir='rtl']) a:hover .arrow { transform: translateX(-6px); }
    @media (max-width: 700px) {
      a { grid-template-columns: 1fr auto; gap: 4px 12px; padding-block: 18px; }
      .what { grid-column: 1; grid-row: 2; }
      .open { grid-row: 1 / span 2; grid-column: 2; align-self: center; }
    }
  `,
})
export class WorkIndex implements OnInit {
  protected readonly t = inject(I18n).t;
  protected readonly kinds = KINDS;
  protected readonly counts = signal<Partial<Record<MarketType, number>>>({});
  private readonly api = inject(MarketApi);

  async ngOnInit(): Promise<void> {
    await Promise.all(KINDS.map(async ({ type }) => {
      try {
        const page = await firstValueFrom(this.api.list({ type }, 0, 1));
        this.counts.update((c) => ({ ...c, [type]: page.total }));
      } catch {
        // no number rather than a wrong one
      }
    }));
  }
}
