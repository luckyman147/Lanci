import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { Opportunities } from '../home/opportunities';

/** O-03 and O-04: the full board, open to visitors; the detail page asks for a sign-in. */
@Component({
  selector: 'app-browse-page',
  imports: [Opportunities],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<main><app-opportunities [pageSize]="12" [initialType]="type()" /></main>',
})
export class BrowsePage {
  /** `?type=LOGO` opens the board already filtered (the route's query parameter is bound as an input). */
  readonly type = input<string>('');
}
