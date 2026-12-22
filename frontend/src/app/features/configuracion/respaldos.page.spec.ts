import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { MessageService } from 'primeng/api';

import { formatearBytes } from '../../shared/formato/bytes';
import { EstadoRespaldos } from './configuracion.api';
import { RespaldosPage } from './respaldos.page';

const ARCHIVO = 'tiqueo_20261219_0800.dump';
const ESTADO: EstadoRespaldos = {
  carpeta: 'C:\\Respaldos',
  hora: '08:00:00',
  automatico: true,
  falla: null,
  respaldos: [{ archivo: ARCHIVO, creadoEn: '2026-12-19T13:00:00Z', bytes: 3355443, previo: false }],
};

/** Deja correr las promesas pendientes y vuelve a pintar. */
async function asentar(fixture: ComponentFixture<unknown>): Promise<void> {
  await new Promise((r) => setTimeout(r));
  fixture.detectChanges();
  await fixture.whenStable();
}

describe('Respaldos', () => {
  async function crear() {
    TestBed.configureTestingModule({
      imports: [RespaldosPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]), MessageService],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(RespaldosPage);
    fixture.detectChanges();
    http.expectOne('/api/respaldos').flush(ESTADO);
    await asentar(fixture);
    return { fixture, http };
  }

  const boton = (texto: string, dentro: ParentNode = document) =>
    [...dentro.querySelectorAll('button')].find((b) => b.textContent?.trim() === texto) as HTMLButtonElement;

  it('solo restaura con la palabra exacta y después pide iniciar sesión', async () => {
    const { fixture, http } = await crear();
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    boton('Restaurar', fixture.nativeElement).click();
    await asentar(fixture);
    const dialogo = document.querySelector('.p-dialog')!;
    const palabra = dialogo.querySelector<HTMLInputElement>('#r-palabra')!;
    const escribir = async (texto: string) => {
      palabra.value = texto;
      palabra.dispatchEvent(new Event('input'));
      await asentar(fixture);
    };

    await escribir('restaurar');
    expect(boton('Restaurar', dialogo).disabled).toBe(true);
    dialogo.querySelector('form')!.dispatchEvent(new Event('submit'));
    http.expectNone(`/api/respaldos/${ARCHIVO}/restaurar`);

    await escribir('RESTAURAR');
    expect(boton('Restaurar', dialogo).disabled).toBe(false);
    dialogo.querySelector('form')!.dispatchEvent(new Event('submit'));
    const peticion = http.expectOne(`/api/respaldos/${ARCHIVO}/restaurar`);
    expect(peticion.request.body).toEqual({ confirmacion: 'RESTAURAR' });
    peticion.flush({ archivo: ARCHIVO, previo: 'tiqueo_20261220_0900_previo.dump' });
    await asentar(fixture);
    expect(navegar).toHaveBeenCalledWith(['/login']);
  });

  it('muestra el error de la copia sin cerrar el diálogo', async () => {
    const { fixture, http } = await crear();
    boton('Copiar a USB', fixture.nativeElement).click();
    http.expectOne('/api/respaldos/unidades').flush([{ ruta: 'E:\\', nombre: 'USB', libre: 1024 }]);
    await asentar(fixture);
    document.querySelector<HTMLButtonElement>('.unidad')!.click();
    http.expectOne(`/api/respaldos/${ARCHIVO}/copiar-usb`)
      .flush({ codigo: 'UNIDAD_NO_DISPONIBLE', detail: 'Esa memoria USB ya no está conectada.' }, { status: 409, statusText: 'Conflict' });
    await asentar(fixture);
    expect(document.querySelector('.p-dialog')!.textContent).toContain('ya no está conectada');
  });

  it('muestra tamaños legibles', () => {
    expect(formatearBytes(900)).toBe('900 B');
    expect(formatearBytes(3355443)).toBe('3,2 MB');
    expect(formatearBytes(31 * 1024 ** 3)).toBe('31 GB');
  });
});
