import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { JobApi } from '../../core/api/job-api';
import { JobView } from '../../core/api/models';
import { describe, problemOf } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

const POLL_MS = 10_000;

/**
 * Where the job stands, above the chat. The student delivers a note and a link; the business confirms or sends it
 * back; when it is complete each side may review the other. The screen asks again every few seconds.
 */
@Component({
  selector: 'app-job-panel',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (job(); as j) {
      <section class="sheet stack" aria-labelledby="job-title">
        <div class="row between">
          <h2 id="job-title">{{ t('job_title') }}</h2>
          <span class="tag" [class.ok]="j.status === 'COMPLETED'" [class.wait]="j.status === 'DELIVERED'">
            {{ t(statusKey(j.status)) }}</span>
        </div>
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

        @if (j.status === 'ACCEPTED') {
          @if (j.delivery?.changesNote) {
            <div class="alert" role="status"><strong>{{ t('job_changes_asked') }}</strong> {{ j.delivery?.changesNote }}</div>
          }
          @if (j.iAmStudent) {
            <form class="stack" (submit)="deliver($event)">
              <label for="note">{{ t('job_note') }}</label>
              <textarea id="note" class="input" rows="3" maxlength="1000" [value]="note()"
                        (input)="note.set($any($event.target).value)"></textarea>
              <label for="link">{{ t('job_link') }}</label>
              <input id="link" class="input" type="url" inputmode="url" placeholder="https://" maxlength="2000"
                     [value]="link()" (input)="link.set($any($event.target).value)" />
              <div><button type="submit" class="btn btn-primary" [disabled]="busy() || !note().trim() || !link().trim()">
                {{ t('job_deliver') }}</button></div>
            </form>
          } @else {
            <p class="muted">{{ t('job_waiting_delivery') }}</p>
          }
        }

        @if (j.status === 'DELIVERED' && j.delivery) {
          <div class="stack">
            <p class="msg">{{ j.delivery.note }}</p>
            <p><a [href]="j.delivery.link" target="_blank" rel="noopener noreferrer">{{ j.delivery.link }}</a></p>
          </div>
          @if (!j.iAmStudent) {
            <div class="row">
              <button type="button" class="btn btn-primary" (click)="confirm()" [disabled]="busy()">{{ t('job_confirm') }}</button>
            </div>
            <form class="stack" (submit)="askChanges($event)">
              <label for="changes">{{ t('job_changes_note') }}</label>
              <textarea id="changes" class="input" rows="2" maxlength="1000" [value]="changes()"
                        (input)="changes.set($any($event.target).value)"></textarea>
              <div><button type="submit" class="btn" [disabled]="busy() || !changes().trim()">{{ t('job_changes') }}</button></div>
            </form>
          } @else {
            <p class="muted">{{ t('job_waiting_confirm') }}</p>
          }
        }

        @if (j.status === 'COMPLETED') {
          @if (j.myReview; as mine) {
            <p>{{ t('job_my_review') }} <span class="stars" [attr.aria-label]="t('job_stars', { n: mine.stars })">{{ stars(mine.stars) }}</span>
              @if (mine.comment) { <span class="muted"> {{ mine.comment }}</span> }</p>
            @if (j.theirReview; as theirs) {
              <p>{{ t('job_their_review') }} <span class="stars" [attr.aria-label]="t('job_stars', { n: theirs.stars })">{{ stars(theirs.stars) }}</span>
                @if (theirs.comment) { <span class="muted"> {{ theirs.comment }}</span> }</p>
            } @else {
              <p class="muted">{{ t('job_their_hidden') }}</p>
            }
          } @else {
            <form class="stack" (submit)="review($event)">
              <p>{{ t('job_review_lead') }}</p>
              <label for="stars">{{ t('job_rating') }}</label>
              <select id="stars" class="input rating" (change)="rating.set(+$any($event.target).value)">
                @for (n of [5, 4, 3, 2, 1]; track n) {
                  <option [value]="n" [selected]="rating() === n">{{ stars(n) }}</option>
                }
              </select>
              <label for="comment">{{ t('job_comment') }}</label>
              <textarea id="comment" class="input" rows="2" maxlength="500" [value]="comment()"
                        (input)="comment.set($any($event.target).value)"></textarea>
              <div><button type="submit" class="btn btn-primary" [disabled]="busy()">{{ t('job_review_send') }}</button></div>
            </form>
          }
        }
      </section>
    }
  `,
  styles: `
    .between { justify-content: space-between; align-items: center; }
    .msg { white-space: pre-wrap; overflow-wrap: anywhere; margin: 0; }
    .rating { width: auto; }
    .stars { letter-spacing: 2px; color: #f2a93b; }
  `,
})
export class JobPanel implements OnInit {
  readonly applicationId = input.required<string>();

  private readonly api = inject(JobApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly job = signal<JobView | null>(null);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly note = signal('');
  protected readonly link = signal('');
  protected readonly changes = signal('');
  protected readonly rating = signal(5);
  protected readonly comment = signal('');
  private timer: ReturnType<typeof setInterval> | undefined;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearInterval(this.timer));
  }

  async ngOnInit(): Promise<void> {
    await this.load();
    this.timer = setInterval(() => {
      if (typeof document === 'undefined' || !document.hidden) void this.load();
    }, POLL_MS);
  }

  protected stars(n: number): string {
    return '★'.repeat(n) + '☆'.repeat(5 - n);
  }

  protected statusKey(status: string): keyof Dictionary {
    return `app_${status}` as keyof Dictionary;
  }

  protected deliver(event: Event): Promise<void> {
    event.preventDefault();
    return this.act(async () => {
      await firstValueFrom(this.api.deliver(this.applicationId(), this.note().trim(), this.link().trim()));
      this.note.set('');
      this.link.set('');
    });
  }

  protected confirm(): Promise<void> {
    return this.act(() => firstValueFrom(this.api.confirm(this.applicationId())));
  }

  protected askChanges(event: Event): Promise<void> {
    event.preventDefault();
    return this.act(async () => {
      await firstValueFrom(this.api.requestChanges(this.applicationId(), this.changes().trim()));
      this.changes.set('');
    });
  }

  protected review(event: Event): Promise<void> {
    event.preventDefault();
    return this.act(() => firstValueFrom(this.api.review(this.applicationId(), this.rating(), this.comment().trim())));
  }

  private async act(action: () => Promise<unknown>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await action();
      await this.load();
    } catch (e) {
      const key = `job_err_${problemOf(e).errors?.[0]?.code}`;
      this.error.set(this.i18n.has(key) ? this.t(key as keyof Dictionary) : describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }

  private async load(): Promise<void> {
    try {
      this.job.set(await firstValueFrom(this.api.job(this.applicationId())));
    } catch {
      // the panel is secondary to the chat: when it cannot load it stays hidden
    }
  }
}
