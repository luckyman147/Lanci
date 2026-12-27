import { ChangeDetectionStrategy, Component, inject, input, model, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { Project } from '../../core/api/models';
import { PortfolioApi } from '../../core/api/portfolio-api';
import { followUpload } from '../../core/http/upload';
import { UploadProgress } from '../../shared/upload-progress';
import { describe, problemOf } from '../../core/api/problem';
import { Dictionary } from '../../core/i18n/fr';
import { I18n } from '../../core/i18n/i18n';

export const MAX_IMAGES = 6;
const MAX_BYTES = 5 * 1024 * 1024;

/** PF-01: up to 6 JPEG or PNG images of 5 MB per project, added and removed one by one. */
@Component({
  selector: 'app-project-images',
  imports: [UploadProgress],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="sheet stack" aria-labelledby="images-title">
      <h2 id="images-title">{{ t('pf_images') }}</h2>
      <p class="hint">{{ t('pf_images_hint') }}</p>
      <ul class="thumbs">
        @for (image of images(); track image.id) {
          <li><img [src]="image.url" [alt]="t('pf_image_alt')" />
            <button type="button" class="btn" (click)="remove(image.id)">{{ t('pf_remove') }}</button></li>
        }
      </ul>
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <app-upload-progress [value]="progress()" [name]="sending()" />
      @if (images().length < max) {
        <div class="field">
          <label for="file">{{ t('pf_add_images') }}</label>
          <input id="file" type="file" class="input" accept="image/jpeg,image/png" multiple (change)="pick($event)" />
        </div>
      }
    </section>
  `,
  styles: `
    .thumbs { list-style: none; margin: 0; padding: 0; display: grid; gap: 12px; grid-template-columns: repeat(auto-fill, minmax(150px, 1fr)); }
    .thumbs li { display: grid; gap: 8px; }
    .thumbs img { width: 100%; aspect-ratio: 4 / 3; object-fit: cover; border-radius: var(--r-field); }
    .thumbs .btn { padding: 6px 12px; font-size: 12.5px; }
  `,
})
export class ProjectImages {
  readonly projectId = input.required<string>();
  readonly images = model<Project['images']>([]);

  private readonly api = inject(PortfolioApi);
  private readonly i18n = inject(I18n);
  protected readonly t = this.i18n.t;
  protected readonly max = MAX_IMAGES;
  protected readonly error = signal('');
  /** The image being sent (with its place among the chosen ones) and how much of it has left. */
  protected readonly progress = signal<number | null>(null);
  protected readonly sending = signal('');

  protected async pick(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    this.error.set('');
    for (const file of files) {
      const early = this.precheck(file);
      if (early) return this.error.set(this.t(early));
      try {
        this.sending.set(files.length > 1 ? `${file.name} (${files.indexOf(file) + 1}/${files.length})` : file.name);
        const image = await followUpload(this.api.addImage(this.projectId(), file), this.progress);
        this.images.update((list) => [...list, image]);
      } catch (e) {
        return this.error.set(this.messageOf(e));
      }
    }
  }

  protected async remove(imageId: string): Promise<void> {
    this.error.set('');
    try {
      await firstValueFrom(this.api.removeImage(this.projectId(), imageId));
      this.images.update((list) => list.filter((i) => i.id !== imageId));
    } catch (e) {
      this.error.set(describe(e, this.i18n).message);
    }
  }

  /** The same limits as the server, checked first so nobody uploads 5 MB to be told no. */
  private precheck(file: File): keyof Dictionary | null {
    if (this.images().length >= MAX_IMAGES) return 'pf_err_TOO_MANY_IMAGES';
    if (!['image/jpeg', 'image/png'].includes(file.type)) return 'pf_err_FILE_TYPE';
    return file.size > MAX_BYTES ? 'pf_err_FILE_TOO_LARGE' : null;
  }

  private messageOf(e: unknown): string {
    const key = `pf_err_${problemOf(e).errors?.[0]?.code}`;
    return this.i18n.has(key) ? this.t(key) : describe(e, this.i18n).message;
  }
}
