import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';
import { providePrimeNG } from 'primeng/config';

import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { GenerarPage } from './generar.page';

const RIFA = { id: 7, nombre: 'Rifa de prueba', fechaSorteo: '2027-01-30', autorizacion: null, estado: 'ACTIVA', premios: 2, ultimoNumero: 10 };
const PREMIOS = [
  { id: 21, orden: 1, nombre: 'Televisor', descripcion: null, retirado: false, conImagen: false, version: 0 },
  { id: 22, orden: 2, nombre: 'Celular', descripcion: null, retirado: false, conImagen: false, version: 0 },
];
const CLIENTE = {
  id: 5, cedula: '1098765432', nombres: 'Participante', apellidos: 'De Prueba', telefono: '3001234567', activo: true,
  autorizaDatosEn: '2026-12-01T10:00:00Z', creadoEn: '2026-12-01T10:00:00Z', creadoPorNombre: 'Ana', importado: false, version: 0,
};

/** C-22: la pantalla del mostrador se opera completa con el teclado (RNF-03, RF-GEN-11). */
describe('GenerarPage con teclado', () => {
  let fixture: ComponentFixture<GenerarPage>;
  let http: HttpTestingController;
  const raiz = () => fixture.nativeElement as HTMLElement;
  const cedula = () => raiz().querySelector<HTMLInputElement>('#gen-cedula')!;
  const cantidad = () => raiz().querySelector<HTMLInputElement>('#gen-cantidad')!;

  beforeEach(async () => {
    localStorage.setItem('tiqueo.ultimo-premio.7', '21');
    TestBed.configureTestingModule({
      imports: [GenerarPage],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), providePrimeNG({ theme: 'none' }), MessageService,
        { provide: RifaActivaStore, useValue: { rifa: signal(RIFA), recargar: () => Promise.resolve() } }],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(GenerarPage);
    document.body.appendChild(raiz());
    fixture.detectChanges();
    http.expectOne('/api/configuracion/operacion').flush({ confirmarCantidadMayorA: 20 });
    http.expectOne('/api/rifas/7').flush({ ...RIFA, premios: PREMIOS });
    await asentar();
    http.expectOne((r) => r.url === '/api/entregas' && r.method === 'GET').flush([]);
    await asentar();
  });

  afterEach(() => {
    fixture.destroy();
    localStorage.clear();
  });

  async function asentar(): Promise<void> {
    await new Promise((listo) => setTimeout(listo));
    fixture.detectChanges();
    await new Promise((listo) => setTimeout(listo));
    fixture.detectChanges();
  }

  async function escribir(campo: HTMLInputElement, valor: string): Promise<void> {
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
    await asentar();
  }

  /** Enter en un campo envía su formulario, como hace el navegador. */
  async function enter(campo: HTMLInputElement): Promise<void> {
    campo.form!.dispatchEvent(new Event('submit', { cancelable: true }));
    await asentar();
  }

  async function tecla(key: string, destino: EventTarget = document): Promise<void> {
    destino.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true }));
    await asentar();
  }

  async function identificar(): Promise<void> {
    await escribir(cedula(), '1098765432');
    await enter(cedula());
    http.expectOne((r) => r.url.startsWith('/api/clientes') && r.urlWithParams.includes('1098765432')).flush(CLIENTE);
    await asentar();
    http.expectOne((r) => r.url === '/api/entregas/conteo').flush({ enRifa: 0, total: 0 });
    await asentar();
  }

  const entregas = () => http.match((r) => r.url === '/api/entregas' && r.method === 'POST');

  it('cédula ⏎ y cantidad ⏎ envían la entrega', async () => {
    await identificar();
    expect(document.activeElement).toBe(cantidad());
    await escribir(cantidad(), '3');
    await enter(cantidad());
    const enviadas = entregas();
    expect(enviadas.length).toBe(1);
    expect(enviadas[0].request.body).toEqual({ rifaId: 7, premioId: 21, clienteId: 5, cantidad: 3 });
  });

  it('F9 envía y una segunda pulsación no repite la entrega', async () => {
    await identificar();
    await tecla('F9');
    await tecla('F9');
    const enviadas = entregas();
    expect(enviadas.length).toBe(1);
    expect(enviadas[0].request.body.cantidad).toBe(1);
  });

  it('Esc limpia y vuelve a la cédula sin entregar nada', async () => {
    await identificar();
    await tecla('Escape');
    expect(cedula().value).toBe('');
    expect(raiz().textContent).not.toContain('Participante De Prueba');
    expect(document.activeElement).toBe(cedula());
    await tecla('F9');
    expect(entregas().length).toBe(0);
  });

  it('las teclas 1-9 eligen el premio, salvo al escribir la cantidad', async () => {
    await identificar();
    await tecla('2', cantidad());
    expect(raiz().querySelector('.premio.elegido')!.textContent).toContain('Televisor');
    await tecla('2');
    expect(raiz().querySelector('.premio.elegido')!.textContent).toContain('Celular');
  });

  it('una cantidad mayor al límite pide confirmar antes de entregar', async () => {
    await identificar();
    await escribir(cantidad(), '50');
    await enter(cantidad());
    expect(entregas().length).toBe(0);
    expect(document.body.textContent).toContain('¿Seguro que son 50 boletas?');
  });

  it('una cédula incompleta no consulta al servidor', async () => {
    await escribir(cedula(), '123');
    await enter(cedula());
    http.expectNone((r) => r.url.startsWith('/api/clientes'));
    expect(raiz().textContent).toContain('La cédula debe tener entre 4 y 10 dígitos.');
  });
});
