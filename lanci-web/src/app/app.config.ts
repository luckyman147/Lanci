import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
  provideZonelessChangeDetection,
} from '@angular/core';
import { provideRouter, withComponentInputBinding, withInMemoryScrolling } from '@angular/router';
import { routes } from './app.routes';
import { AuthService } from './core/auth/auth-service';
import { authInterceptor, headersInterceptor } from './core/auth/interceptors';
import { envelopeInterceptor } from './core/http/envelope';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideZonelessChangeDetection(),
    // query parameters (?token=, ?email=, ?role=) arrive as component inputs
    provideRouter(routes, withComponentInputBinding(), withInMemoryScrolling({ anchorScrolling: 'enabled' })),
    provideHttpClient(withFetch(), withInterceptors([headersInterceptor, authInterceptor, envelopeInterceptor])),
    // restores the session before the first page opens, so a reload keeps you signed in
    provideAppInitializer(() => inject(AuthService).restoreSession()),
  ],
};
