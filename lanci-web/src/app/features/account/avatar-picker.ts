import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { describe } from '../../core/api/problem';
import { AuthStore } from '../../core/auth/auth-store';
import { followUpload } from '../../core/http/upload';
import { I18n } from '../../core/i18n/i18n';
import { Avatar } from '../../shared/avatar';
import { UploadProgress } from '../../shared/upload-progress';
import { AvatarEditor } from './avatar-editor';

const MAX_SOURCE_BYTES = 10 * 1024 * 1024;

/**
 * Profile: add, change, edit or remove the picture. A chosen photo (or the current one, with Edit) opens in an editor
 * to move and zoom it; the kept square is shrunk in the browser, then sent with a progress bar.
 */
@Component({
  selector: 'app-avatar-picker',
  imports: [Avatar, UploadProgress, AvatarEditor],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="picker">
      <app-avatar [url]="store.user()?.profile?.avatarUrl" [initials]="store.initials()" [size]="72" />
      <div class="stack buttons">
        <div class="row">
          <label class="btn" [attr.aria-disabled]="busy()">
            {{ t(store.user()?.profile?.avatarUrl ? 'av_change' : 'av_upload') }}
            <input id="avatar-file" type="file" accept="image/jpeg,image/png,image/webp" (change)="pick($event)" [disabled]="busy()" hidden />
          </label>
          @if (store.user()?.profile?.avatarUrl) {
            <button type="button" class="btn" id="avatar-edit" (click)="edit()" [disabled]="busy()">{{ t('av_edit') }}</button>
            <button type="button" class="btn" id="avatar-remove" (click)="remove()" [disabled]="busy()">{{ t('av_remove') }}</button>
          }
        </div>
        <span class="hint">{{ t('av_hint') }}</span>
        <app-upload-progress [value]="progress()" [name]="fileName()" />
        @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      </div>
    </div>
    @if (editing(); as source) {
      <app-avatar-editor [source]="source" (done)="upload($event)" (cancelled)="editing.set(null)" />
    }
  `,
  styles: `
    .picker { display: flex; gap: 20px; align-items: flex-start; }
    .buttons { flex: 1; min-width: 0; }
    .row { display: flex; gap: 8px; flex-wrap: wrap; }
  `,
})
export class AvatarPicker {
  protected readonly store = inject(AuthStore);
  private readonly api = inject(AuthApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;

  protected readonly busy = signal(false);
  protected readonly progress = signal<number | null>(null);
  protected readonly fileName = signal('');
  protected readonly error = signal('');
  /** The image open in the editor: a file just chosen, or the current picture. */
  protected readonly editing = signal<Blob | null>(null);

  protected pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    this.error.set('');
    if (!/^image\/(jpeg|png|webp)$/.test(file.type)) {
      this.error.set(this.t('av_err_type'));
      return;
    }
    if (file.size > MAX_SOURCE_BYTES) {
      this.error.set(this.t('av_err_large'));
      return;
    }
    this.fileName.set(file.name);
    this.editing.set(file);
  }

  /** Opens the current picture in the editor, to move or zoom it. */
  protected async edit(): Promise<void> {
    const url = this.store.user()?.profile?.avatarUrl;
    if (!url) return;
    this.busy.set(true);
    this.error.set('');
    try {
      const response = await fetch(url);
      if (!response.ok) throw new Error('not found');
      this.fileName.set('avatar.jpg');
      this.editing.set(await response.blob());
    } catch {
      this.error.set(this.t('av_err_open'));
    } finally {
      this.busy.set(false);
    }
  }

  protected async upload(picture: Blob): Promise<void> {
    this.editing.set(null);
    this.busy.set(true);
    this.error.set('');
    try {
      this.store.setUser(await followUpload(this.api.setAvatar(picture), this.progress));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }

  protected async remove(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      this.store.setUser(await firstValueFrom(this.api.removeAvatar()));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    } finally {
      this.busy.set(false);
    }
  }
}
