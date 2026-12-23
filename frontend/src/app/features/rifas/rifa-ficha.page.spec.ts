import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';
import { providePrimeNG } from 'primeng/config';

import { AuthStore } from '../../core/auth/auth.store';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifaFichaPage } from './rifa-ficha.page';

const premio = (id: number, nombre: string, retirado = false) =>
  ({ id, orden: id, nombre, descripcion: null, retirado, conImagen: id === 1, version: 4 });
const RIFA = {
  id: 7, nombre: 'Rifa de prueba', descripcion: null, fechaSorteo: '2027-01-30', autorizacion: null, estado: 'ACTIVA', ultimoNumero: 12,
  tieneBoletas: true, creadoEn: '2026-12-01T10:00:00Z', actualizadoEn: '2026-12-01T10:00:00Z', version: 1, transiciones: ['CERRADA'],
  premios: [premio(1, 'Televisor'), premio(2, 'Celular'), premio(3, 'Bono', true)],
};

describe('RifaFichaPage', () => {
  let fixture: ComponentFixture<RifaFichaPage>;
  let http: HttpTestingController;
  const raiz = () => fixture.nativeElement as HTMLElement;
  const boton = (nombre: string) => raiz().querySelector<HTMLButtonElement>(`button[aria-label="${nombre}"]`);

  async function abrir(admin: boolean): Promise<void> {
    TestBed.configureTestingModule({
      imports: [RifaFichaPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), providePrimeNG({ theme: 'none' }), MessageService,
        { provide: AuthStore, useValue: { esAdmin: signal(admin) } },
        { provide: RifaActivaStore, useValue: { rifa: signal(null), recargar: () => Promise.resolve() } }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(RifaFichaPage);
    fixture.componentRef.setInput('id', 7);
    fixture.detectChanges();
    http.expectOne('/api/rifas/7').flush(RIFA);
    http.expectOne('/api/rifas/7/resumen').flush({ entregadas: 12, anuladas: 2, participantes: 5, premios: [{ premioId: 1, entregadas: 12, anuladas: 2 }] });
    await new Promise((listo) => setTimeout(listo));
    fixture.detectChanges();
  }

  it('muestra las boletas de la rifa y de cada premio', async () => {
    await abrir(false);
    const cifras = [...raiz().querySelectorAll('.cifras dd')].map((d) => d.textContent!.trim());
    expect(cifras).toEqual(['12', '2', '5', '000012']);
    const filas = [...raiz().querySelectorAll('td[data-etiqueta="Boletas"]')].map((d) => d.textContent!.replace(/\s+/g, ' ').trim());
    expect(filas).toEqual(['12 (2 anuladas)', '0', '0']);
    expect(boton('Bajar Televisor')).toBeNull();
  });

  it('el administrador baja un premio y los retirados no cuentan', async () => {
    await abrir(true);
    expect(boton('Subir Televisor')!.disabled).toBe(true);
    expect(boton('Bajar Celular')!.disabled).toBe(true);
    boton('Bajar Televisor')!.click();
    const peticion = http.expectOne('/api/rifas/7/premios/orden');
    expect(peticion.request.body).toEqual({ premios: [2, 1] });
  });
});
