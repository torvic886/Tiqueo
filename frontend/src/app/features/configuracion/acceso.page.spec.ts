import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import jsQR from 'jsqr';
import { MessageService } from 'primeng/api';

import { CodigoQr } from '../../shared/ui/codigo-qr';
import { AccesoPage } from './acceso.page';
import { AccesoRed } from './configuracion.api';

const APAGADO: AccesoRed = { activo: false, error: null, url: null, urlNombre: null, puerto: 8443, huella: null };
const ACTIVO: AccesoRed = { ...APAGADO, activo: true, url: 'https://192.168.1.50:8443', urlNombre: 'https://caja.local:8443', huella: 'AA:BB' };

async function asentar(fixture: ComponentFixture<unknown>): Promise<void> {
  await new Promise((r) => setTimeout(r));
  fixture.detectChanges();
  await fixture.whenStable();
}

describe('Acceso desde otros dispositivos', () => {
  async function crear(estado: AccesoRed) {
    TestBed.configureTestingModule({
      imports: [AccesoPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), MessageService],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(AccesoPage);
    fixture.detectChanges();
    http.expectOne('/api/acceso').flush(estado);
    await asentar(fixture);
    return { fixture, http, pagina: fixture.nativeElement as HTMLElement };
  }

  const boton = (texto: string) =>
    [...document.querySelectorAll<HTMLButtonElement>('.p-dialog button')].find((b) => b.textContent?.trim() === texto)!;

  it('encender pide confirmación y muestra los códigos', async () => {
    const { fixture, http, pagina } = await crear(APAGADO);
    expect(pagina.querySelector('tq-codigo-qr')).toBeNull();
    pagina.querySelector<HTMLInputElement>('p-toggleswitch input')!.click();
    await asentar(fixture);
    http.expectNone('/api/acceso');
    boton('Activar').click();
    const peticion = http.expectOne('/api/acceso');
    expect(peticion.request.method).toBe('PUT');
    expect(peticion.request.body).toEqual({ activo: true });
    peticion.flush(ACTIVO);
    await asentar(fixture);
    http.expectOne('/api/acceso/firewall').flush({ publica: true, regla: false });
    await asentar(fixture);
    expect(pagina.querySelectorAll('tq-codigo-qr').length).toBe(2);
    expect(pagina.textContent).toContain('https://192.168.1.50:8443');
    expect(pagina.textContent).toContain('Red pública');
    expect(pagina.textContent).toContain('-LocalPort 8443 -Profile Private -RemoteAddress LocalSubnet');
  });

  it('cancelar deja el interruptor apagado', async () => {
    const { fixture, http, pagina } = await crear(APAGADO);
    const interruptor = pagina.querySelector<HTMLInputElement>('p-toggleswitch input')!;
    interruptor.click();
    await asentar(fixture);
    boton('Cancelar').click();
    await vi.waitFor(async () => {
      await asentar(fixture);
      expect(interruptor.checked).toBe(false);
    });
    http.verify();
  });

  it('en este equipo se apaga sin preguntar', async () => {
    const { fixture, http, pagina } = await crear(ACTIVO);
    http.expectOne('/api/acceso/firewall').flush({ publica: false, regla: true });
    pagina.querySelector<HTMLInputElement>('p-toggleswitch input')!.click();
    http.expectOne('/api/acceso').flush(APAGADO);
    await asentar(fixture);
    expect(pagina.querySelector('tq-codigo-qr')).toBeNull();
  });
});

describe('CodigoQr', () => {
  it('se puede leer con el lector de Tiqueo', () => {
    const texto = 'https://192.168.1.50:8443/api/acceso/tiqueo.crt';
    const fixture = TestBed.createComponent(CodigoQr);
    fixture.componentRef.setInput('texto', texto);
    fixture.componentRef.setInput('descripcion', 'Prueba');
    fixture.detectChanges();
    const svg = (fixture.nativeElement as HTMLElement).querySelector('svg')!;
    const lado = Number(svg.getAttribute('viewBox')!.split(' ')[2]);
    const escala = 4;
    const ancho = lado * escala;
    const pixeles = new Uint8ClampedArray(ancho * ancho * 4).fill(255);
    for (const [, x, y] of svg.querySelector('path')!.getAttribute('d')!.matchAll(/M(\d+) (\d+)h/g)) {
      for (let i = 0; i < escala * escala; i++) {
        const p = ((Number(y) * escala + Math.floor(i / escala)) * ancho + Number(x) * escala + (i % escala)) * 4;
        pixeles[p] = pixeles[p + 1] = pixeles[p + 2] = 0;
      }
    }
    expect(jsQR(pixeles, ancho, ancho)?.data).toBe(texto);
  });
});
