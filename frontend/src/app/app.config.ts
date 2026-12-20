import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors, withXsrfConfiguration } from '@angular/common/http';
import localeEsCo from '@angular/common/locales/es-CO';
import { ApplicationConfig, LOCALE_ID, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { MessageService } from 'primeng/api';
import { providePrimeNG } from 'primeng/config';

import { routes } from './app.routes';
import { erroresInterceptor } from './core/http/errores.interceptor';
import { TiqueoPreset } from './core/tema/tiqueo-preset';

registerLocaleData(localeEsCo);

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    // CSRF: Spring entrega la cookie XSRF-TOKEN y Angular la devuelve en X-XSRF-TOKEN (04_ARQUITECTURA §5)
    provideHttpClient(
      withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
      withInterceptors([erroresInterceptor]),
    ),
    providePrimeNG({
      theme: {
        preset: TiqueoPreset,
        options: {
          darkModeSelector: false,
          cssLayer: { name: 'primeng', order: 'theme, base, primeng, components, utilities' },
        },
      },
      translation: {
        accept: 'Aceptar',
        reject: 'Cancelar',
        passwordPrompt: 'Escriba una contraseña',
        emptyMessage: 'Sin resultados',
      },
    }),
    MessageService,
    { provide: LOCALE_ID, useValue: 'es-CO' },
  ],
};
