import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter, withComponentInputBinding } from '@angular/router';

import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(),                               // HttpClient para falar com as APIs REST
    provideRouter(routes, withComponentInputBinding()), // parâmetros da rota (:id) chegam como input()
  ],
};
