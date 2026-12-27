import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { routes } from './app.routes';
import { envelopeInterceptor } from './core/http/envelope';
import { appHeaderInterceptor, tokenInterceptor } from './core/interceptors';
import { Session } from './core/session';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withFetch(), withInterceptors([appHeaderInterceptor, tokenInterceptor, envelopeInterceptor])),
    // a reload keeps a signed-in team member signed in
    provideAppInitializer(() => inject(Session).restore()),
  ],
};
