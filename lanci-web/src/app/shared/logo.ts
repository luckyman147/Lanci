import { ChangeDetectionStrategy, Component } from '@angular/core';

/** The LANCI logo (mark and white wordmark on a transparent background, made for the navy bar). */
@Component({
  selector: 'app-logo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<img src="logo.png" alt="LANCI" height="34" />`,
  styles: `
    :host { display: inline-flex; align-items: center; }
    img { height: 34px; width: auto; display: block; }
  `,
})
export class Logo {}
