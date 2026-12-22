import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { problemaDe } from '../../core/models/api';
import { ReportesApi } from './reportes.api';
import { escala, etiquetaPunto, FiltrosReporte } from './reportes.models';

const SIN_FILTROS: FiltrosReporte = { rifa: null, premio: null, usuario: null, cedula: '', desde: null, hasta: null };

describe('Reportes', () => {
  it('el eje usa números redondos y cubre el máximo', () => {
    expect(escala(1)).toEqual([0, 1]);
    expect(escala(5)).toEqual([0, 2, 4, 6]);
    expect(escala(212)).toEqual([0, 100, 200, 300]);
  });

  it('nombra días y meses', () => {
    expect(etiquetaPunto('2026-12-09', 'DIA')).toBe('9 dic');
    expect(etiquetaPunto('2026-09-01', 'MES')).toBe('sep 2026');
  });

  it('envía solo los filtros con valor y conserva el mensaje de error de una descarga', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const descarga = TestBed.inject(ReportesApi).descargar('boletas', 'pdf', { ...SIN_FILTROS, rifa: 3 });
    const peticion = http.expectOne('/api/reportes/boletas?rifa=3&formato=pdf');
    peticion.flush(new Blob([JSON.stringify({ codigo: 'REPORTE_MUY_GRANDE', detail: 'Use Excel.' })]), {
      status: 409, statusText: 'Conflict',
    });
    const error = await descarga.catch((e: unknown) => e);
    expect(problemaDe(error)).toMatchObject({ status: 409, codigo: 'REPORTE_MUY_GRANDE', detail: 'Use Excel.' });
    http.verify();
  });
});
