import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';

import { BoletaReimprimible, ReimprimirDialogo } from './reimprimir.dialogo';

async function asentar(fixture: ComponentFixture<unknown>): Promise<void> {
  await new Promise((r) => setTimeout(r));
  fixture.detectChanges();
  await fixture.whenStable();
}

describe('Reimprimir boletas (RF-PRN-05)', () => {
  async function abrir(boletas: BoletaReimprimible[]) {
    TestBed.configureTestingModule({
      imports: [ReimprimirDialogo],
      providers: [provideHttpClient(), provideHttpClientTesting(), MessageService],
    });
    const fixture = TestBed.createComponent(ReimprimirDialogo);
    fixture.componentRef.setInput('boletas', boletas);
    fixture.detectChanges();
    await asentar(fixture);
    return { fixture, http: TestBed.inject(HttpTestingController) };
  }
  const boton = (texto: string) =>
    [...document.querySelectorAll<HTMLButtonElement>('.p-dialog button')].find((b) => b.textContent?.trim() === texto)!;

  it('exige motivo y haber retirado la dañada', async () => {
    const { fixture, http } = await abrir([{ id: 7, numero: 103, copia: 1 }]);
    expect(boton('Reimprimir').disabled).toBe(true);
    boton('Atasco').click();
    await asentar(fixture);
    expect(boton('Reimprimir').disabled).toBe(true);
    document.querySelector<HTMLInputElement>('#reimp-retirada')!.click();
    await asentar(fixture);
    expect(boton('Reimprimir').disabled).toBe(false);
    document.querySelector('.p-dialog form')!.dispatchEvent(new Event('submit'));
    const peticion = http.expectOne('/api/boletas/7/reimprimir');
    expect(peticion.request.body).toEqual({ motivo: 'Atasco', retirada: true });
  });

  it('de un lote solo reimprime las elegidas', async () => {
    const { fixture, http } = await abrir([{ id: 1, numero: 1, copia: 1 }, { id: 2, numero: 2, copia: 1 }]);
    const hecho = vi.fn();
    fixture.componentInstance.hecho.subscribe(hecho);
    boton('000002').click();
    boton('Borrosa').click();
    document.querySelector<HTMLInputElement>('#reimp-retirada')!.click();
    await asentar(fixture);
    document.querySelector('.p-dialog form')!.dispatchEvent(new Event('submit'));
    http.expectNone('/api/boletas/1/reimprimir');
    http.expectOne('/api/boletas/2/reimprimir').flush({});
    await asentar(fixture);
    expect(hecho).toHaveBeenCalledOnce();
  });
});
