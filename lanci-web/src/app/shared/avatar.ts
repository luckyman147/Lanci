import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** A person's picture, or their initials when there is none. The size is the width of the circle in pixels. */
@Component({
  selector: 'app-avatar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (url(); as src) {
      <img [src]="src" alt="" [style.width.px]="size()" [style.height.px]="size()" />
    } @else {
      <span class="initials" aria-hidden="true" [style.width.px]="size()" [style.height.px]="size()"
            [style.font-size.px]="size() * 0.36">{{ initials() }}</span>
    }
  `,
  styles: `
    :host { display: inline-flex; flex: none; }
    img { border-radius: 50%; object-fit: cover; display: block; background: #eef0f7; }
    .initials { border-radius: 50%; display: grid; place-items: center; background: var(--blue); color: #fff;
      font-family: var(--display); font-weight: 600; }
  `,
})
export class Avatar {
  readonly url = input<string | null | undefined>(null);
  readonly initials = input('');
  readonly size = input(32);
  protected readonly has = computed(() => !!this.url());
}
