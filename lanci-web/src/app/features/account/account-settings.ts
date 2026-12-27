import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { I18n, Lang } from '../../core/i18n/i18n';
import { Dictionary } from '../../core/i18n/fr';
import { AvatarPicker } from './avatar-picker';
import { NotificationSettings } from './notification-settings';
import { PrivacySettings } from './privacy-settings';
import { SecondFactorSettings } from './second-factor-settings';
import { VerificationSettings } from './verification-settings';

type Section = 'profile' | 'verification' | 'notifications' | 'privacy';

/** W16: account settings. Name, display name and language belong to the user's Profile. */
@Component({
  selector: 'app-account-settings',
  imports: [ReactiveFormsModule, AvatarPicker, RouterLink, SecondFactorSettings, VerificationSettings, NotificationSettings, PrivacySettings],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page wide">
      <h1>{{ t('settings_title') }}</h1>
      <div class="layout">
        <nav class="side" aria-label="settings">
          @for (item of sections; track item.id) {
            <button type="button" class="item" [class.active]="section() === item.id"
                    [attr.aria-current]="section() === item.id ? 'page' : null" [id]="'tab-' + item.id"
                    (click)="section.set(item.id)">{{ t(item.label) }}</button>
          }
          @if (store.can('portfolio:own:manage')) {
            <a class="item" id="tab-portfolio" routerLink="/app/portfolio">{{ t('menu_portfolio') }}</a>
          }
        </nav>

        <div class="sheet">
          @switch (section()) {
          @case ('profile') {
          <form class="stack section" [formGroup]="form" (ngSubmit)="save()" novalidate>
            <h2>{{ t('settings_profile') }}</h2>
            <div class="profile">
              <app-avatar-picker class="picker" />
              <div class="stack fields">
                <div class="field">
                  <label for="displayName">{{ t('display_name') }}</label>
                  <input id="displayName" class="input" formControlName="displayName" />
                </div>
                <div class="two">
                  <div class="field">
                    <label for="firstName">{{ t('first_name') }}</label>
                    <input id="firstName" class="input" formControlName="firstName" />
                  </div>
                  <div class="field">
                    <label for="lastName">{{ t('last_name') }}</label>
                    <input id="lastName" class="input" formControlName="lastName" />
                  </div>
                </div>
              </div>
            </div>
            @if (saved()) { <div class="alert ok" role="status">{{ t('saved') }}</div> }
            @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
            <div><button class="btn btn-primary" type="submit" [disabled]="busy() || form.invalid || form.pristine">{{ t('save') }}</button></div>
          </form>

          <hr class="rule" />

          <section class="stack section">
            <h2>{{ t('settings_language') }}</h2>
            <div class="row" role="radiogroup" [attr.aria-label]="t('settings_language')">
              @for (l of languages; track l.code) {
                <button type="button" role="radio" class="chip" [attr.aria-checked]="i18n.lang() === l.code"
                        (click)="chooseLanguage(l.code)">{{ t(l.label) }}</button>
              }
            </div>
          </section>

          <hr class="rule" />

          <app-second-factor-settings />
          }
          @case ('verification') { <app-verification-settings /> }
          @case ('notifications') { <app-notification-settings /> }
          @case ('privacy') { <app-privacy-settings /> }
          }
        </div>
      </div>
    </main>
  `,
  styles: `
    .wide { max-width: 1000px; }
    .layout { display: grid; grid-template-columns: 200px 1fr; gap: 40px; margin-top: 28px; align-items: start; }
    .side { display: grid; gap: 2px; }
    .item { padding: 9px 14px; color: var(--muted); text-decoration: none; font: inherit; font-weight: 600; cursor: pointer; text-align: start; background: none; border: 0; border-inline-start: 3px solid transparent; }
    .item.active { color: var(--ink); border-inline-start-color: var(--blue); background: var(--sheet); }
    .sheet { padding: 0; }
    .section { padding: 28px; }
    .profile { display: grid; gap: 20px; }
    .fields { flex: 1; }
    .two { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
    .avatar { width: 64px; height: 64px; border-radius: 50%; display: grid; place-items: center; flex: none;
      background: var(--blue); color: #fff; font-family: var(--display); font-size: 22px; font-weight: 600; }
    @media (max-width: 800px) { .layout, .two { grid-template-columns: 1fr; gap: 20px; } .profile { flex-direction: column; } }
  `,
})
export class AccountSettings {
  protected readonly store = inject(AuthStore);
  protected readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  private readonly api = inject(AuthApi);

  protected readonly busy = signal(false);
  protected readonly saved = signal(false);
  protected readonly error = signal('');
  protected readonly section = signal<Section>('profile');
  protected readonly sections: { id: Section; label: keyof Dictionary }[] = [
    { id: 'profile', label: 'settings_profile' }, { id: 'verification', label: 'settings_verification' },
    { id: 'notifications', label: 'settings_notifications' }, { id: 'privacy', label: 'settings_privacy' },
  ];
  protected readonly languages: { code: Lang; label: keyof Dictionary }[] = [
    { code: 'fr', label: 'lang_fr' }, { code: 'en', label: 'lang_en' }, { code: 'ar', label: 'lang_ar' },
  ];

  protected readonly form = new FormGroup({
    displayName: new FormControl(this.store.user()?.profile.displayName ?? '', { nonNullable: true, validators: [Validators.required] }),
    firstName: new FormControl(this.store.user()?.profile.firstName ?? '', { nonNullable: true, validators: [Validators.required] }),
    lastName: new FormControl(this.store.user()?.profile.lastName ?? '', { nonNullable: true, validators: [Validators.required] }),
  });

  protected async save(): Promise<void> {
    await this.update(this.form.getRawValue());
    this.form.markAsPristine();
  }

  /** The language is saved in the profile, so emails arrive in it too. */
  protected async chooseLanguage(lang: Lang): Promise<void> {
    this.i18n.set(lang);
    await this.update({ locale: lang });
  }

  private async update(changes: Parameters<AuthApi['updateProfile']>[0]): Promise<void> {
    this.busy.set(true);
    this.saved.set(false);
    this.error.set('');
    try {
      this.store.setUser(await firstValueFrom(this.api.updateProfile(changes)));
      this.saved.set(true);
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
