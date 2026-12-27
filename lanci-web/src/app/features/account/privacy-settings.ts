import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { PrivacyView } from '../../core/api/models';
import { describe } from '../../core/api/problem';
import { I18n } from '../../core/i18n/i18n';

/** Settings, Privacy: what the account holds, when the terms were accepted, and a download of the account data. */
@Component({
  selector: 'app-privacy-settings',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="stack section" aria-labelledby="pv-title">
      <h2 id="pv-title">{{ t('pv_title') }}</h2>
      <p class="muted measure">{{ t('pv_lead') }}</p>
      @if (message()) { <div class="alert ok" role="status">{{ message() }}</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

      @if (view(); as v) {
        <ul class="facts" id="pv-facts">
          @if (v.termsVersion && v.termsAcceptedAt) {
            <li>{{ t('pv_terms', { version: v.termsVersion, date: day(v.termsAcceptedAt) }) }}</li>
          }
          <li>{{ t('pv_member', { date: day(v.memberSince) }) }}</li>
          <li>{{ t(v.secondFactorEnabled ? 'pv_two_step_on' : 'pv_two_step_off') }}</li>
        </ul>
      }

      <h3>{{ t('pv_stored_title') }}</h3>
      <p class="muted measure">{{ t('pv_stored_body') }}</p>

      <h3>{{ t('pv_download_title') }}</h3>
      <p class="muted measure">{{ t('pv_download_body') }}</p>
      <div><button type="button" class="btn" id="pv-download" (click)="download()" [disabled]="busy()">{{ t('pv_download') }}</button></div>
    </section>
  `,
  styles: `
    :host { display: block; padding: 28px; }
    .facts { margin: 0; padding-inline-start: 20px; display: grid; gap: 6px; }
  `,
})
export class PrivacySettings implements OnInit {
  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly view = signal<PrivacyView | null>(null);
  protected readonly busy = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');

  ngOnInit(): void {
    void this.run(async () => this.view.set(await firstValueFrom(this.api.privacy())));
  }

  protected day(iso: string): string {
    return new Intl.DateTimeFormat(this.i18n.lang(), { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(iso));
  }

  protected download(): void {
    void this.run(async () => {
      const data = await firstValueFrom(this.api.exportData());
      const file = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(file);
      const link = document.createElement('a');
      link.href = url;
      link.download = 'lanci-account-data.json';
      link.click();
      URL.revokeObjectURL(url);
      this.message.set(this.t('pv_downloaded'));
    });
  }

  private async run(work: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.message.set('');
    this.error.set('');
    try {
      await work();
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
