import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AdminApi } from '../core/admin-api';
import { AiStats } from '../core/models';
import { messageOf } from '../core/problem';
import { Session } from '../core/session';
import { barHeights, words } from './parts';

/** AI-04: how much the assistant is used. Counters only: no conversation and no person is shown. */
@Component({
  selector: 'bo-ai-monitor',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="pg-top"><span class="small">Assistant</span><h1>AI monitor</h1></header>
    <div class="pg-body">
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      @if (stats(); as s) {
        <div class="pg-grid">
          <div class="sheet pg-stat"><span class="small">Messages today</span><strong>{{ s.today.messages }}</strong>
            <span class="small">{{ s.today.activeUsers }} {{ s.today.activeUsers === 1 ? 'person' : 'people' }} wrote</span></div>
          <div class="sheet pg-stat"><span class="small">People at their limit today</span><strong>{{ s.today.usersAtLimit }}</strong>
            <span class="small">limit: {{ s.dailyLimit }} messages a day</span></div>
          <div class="sheet pg-stat"><span class="small">Conversations</span><strong>{{ s.conversations.total }}</strong>
            <span class="small">kept 90 days at most</span></div>
          <div class="sheet pg-stat"><span class="small">Messages stored</span><strong>{{ s.messages.total }}</strong>
            <span class="small">about {{ s.messages.estimatedTokens }} tokens (estimate)</span></div>
        </div>
        <div class="pg-two">
          <section class="sheet stack"><h2>Messages sent, last 14 days</h2>
            <div class="pg-bars" role="img" aria-label="Messages per day">
              @for (d of s.messages.perDay; track d.day; let k = $index) {
                <div class="col"><span class="num">{{ d.count }}</span><div class="bar" [style.height.px]="heights(s)[k] * 0.8"></div>
                  <span class="day">{{ d.day.slice(8) }}</span></div>
              }
            </div></section>
          <section class="sheet stack"><h2>How it runs</h2>
            <dl class="pg-dl">
              <dt>Provider</dt><dd>{{ s.provider ?? '–' }}</dd>
              <dt>Model</dt><dd>{{ s.model ?? '–' }}</dd>
              @for (p of purposes(s); track p[0]) { <dt>{{ purposeLabel(p[0]) }}</dt><dd>{{ p[1] }} conversations</dd> }
            </dl>
            @if (session.can('catalog:manage')) { <p><a routerLink="/admin/settings">Change the daily limit in Settings</a></p> }
            <p class="small">Only counters are shown here. Students' conversations stay private.</p>
          </section>
        </div>
      } @else if (!error()) {
        <div class="sheet"><span class="spinner" role="status"></span></div>
      }
    </div>
  `,
})
export class AiMonitor implements OnInit {
  private readonly api = inject(AdminApi);
  protected readonly session = inject(Session);
  protected readonly stats = signal<AiStats | null>(null);
  protected readonly error = signal('');

  async ngOnInit(): Promise<void> {
    try {
      this.stats.set(await firstValueFrom(this.api.aiStats()));
    } catch (e) {
      this.error.set(messageOf(e));
    }
  }

  protected heights(s: AiStats): number[] {
    return barHeights(s.messages.perDay.map((d) => d.count));
  }

  protected purposes(s: AiStats): [string, number][] {
    return Object.entries(s.conversations.byPurpose);
  }

  protected purposeLabel(code: string): string {
    return code === 'student_help' ? 'Student help' : code === 'business_brief' ? 'Business briefs' : words(code);
  }
}
