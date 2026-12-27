import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { AssistantFab } from './shared/assistant-fab';
import { Footer } from './shared/footer';
import { Header } from './shared/header';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Header, Footer, AssistantFab],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (!admin()) { <app-header /> }
    <router-outlet />
    @if (!admin()) { <app-footer /><app-assistant-fab /> }
  `,
})
export class App {
  private readonly router = inject(Router);
  /** The back office has its own frame (sidebar), so the public header and footer step aside. */
  protected readonly admin = signal(this.router.url.startsWith('/admin'));

  constructor() {
    const sub = this.router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe((e) => {
      this.admin.set((e as NavigationEnd).urlAfterRedirects.startsWith('/admin'));
    });
    inject(DestroyRef).onDestroy(() => sub.unsubscribe());
  }
}
