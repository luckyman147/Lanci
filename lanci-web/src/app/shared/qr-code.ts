import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import qrcode from 'qrcode-generator';

/** Quiet zone around the code, in modules (the QR standard asks for four). */
const QUIET = 4;

/**
 * Draws a text (here the otpauth:// address of an authenticator app) as a QR code, in the page, as one SVG path.
 * Nothing is sent anywhere: the secret never leaves the browser except to the API that issued it.
 */
@Component({
  selector: 'app-qr-code',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <svg class="qr" role="img" [attr.aria-label]="label()" [attr.viewBox]="drawing().box" shape-rendering="crispEdges">
      <rect width="100%" height="100%" fill="#fff" />
      <path [attr.d]="drawing().path" fill="#000" />
    </svg>
  `,
  styles: `
    :host { display: inline-block; }
    .qr { display: block; width: 100%; height: auto; max-width: 220px; min-width: 160px; border: 1px solid var(--rule); }
  `,
})
export class QrCode {
  readonly text = input.required<string>();
  readonly label = input('');

  protected readonly drawing = computed(() => {
    const code = qrcode(0, 'M');
    code.addData(this.text());
    code.make();
    const size = code.getModuleCount();
    let path = '';
    for (let row = 0; row < size; row++) {
      for (let col = 0; col < size; col++) {
        if (!code.isDark(row, col)) {
          continue;
        }
        let end = col;
        while (end + 1 < size && code.isDark(row, end + 1)) {
          end++;
        }
        path += `M${col + QUIET} ${row + QUIET}h${end - col + 1}v1h-${end - col + 1}z`;
        col = end;
      }
    }
    const total = size + QUIET * 2;
    return { box: `0 0 ${total} ${total}`, path };
  });
}
