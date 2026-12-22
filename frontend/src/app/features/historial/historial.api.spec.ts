import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { HistorialApi, parametros } from './historial.api';
import { SIN_FILTROS } from './historial.models';

describe('HistorialApi', () => {
  it('envía solo los filtros con valor', () => {
    const params = parametros({ ...SIN_FILTROS, rifa: 3, q: '000102', desde: '2026-12-01' }, 1, 20);
    expect(params.toString()).toBe('pagina=1&tamano=20&rifa=3&q=000102&desde=2026-12-01');
  });

  it('anula con el motivo en el cuerpo', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(HistorialApi).anular(7, 'Cédula equivocada').subscribe();
    const peticion = http.expectOne('/api/boletas/7/anular');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual({ motivo: 'Cédula equivocada' });
    http.verify();
  });
});
