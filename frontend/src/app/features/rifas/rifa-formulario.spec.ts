import { ComponentFixture, TestBed } from '@angular/core/testing';
import { providePrimeNG } from 'primeng/config';

import { DatosRifa } from '../../core/rifas/rifas.models';
import { RifaFormulario } from './rifa-formulario';

describe('RifaFormulario', () => {
  let fixture: ComponentFixture<RifaFormulario>;
  let emitido: DatosRifa | null;

  beforeEach(async () => {
    TestBed.configureTestingModule({ imports: [RifaFormulario], providers: [providePrimeNG({ theme: 'none' })] });
    fixture = TestBed.createComponent(RifaFormulario);
    emitido = null;
    fixture.componentInstance.guardar.subscribe((d) => (emitido = d));
    await fixture.whenStable();
  });

  const raiz = () => fixture.nativeElement as HTMLElement;

  async function enviar(): Promise<void> {
    raiz().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('exige nombre y fecha del sorteo', async () => {
    await enviar();
    expect(emitido).toBeNull();
    expect(raiz().textContent).toContain('Escriba el nombre de la rifa.');
    expect(raiz().textContent).toContain('Elija la fecha del sorteo.');
  });

  it('envía la fecha en formato ISO y los opcionales vacíos como null', async () => {
    fixture.componentRef.setInput('inicial', { nombre: '  Rifa   Navideña ', fechaSorteo: '2027-01-30' });
    await fixture.whenStable();
    await enviar();
    expect(emitido).toEqual({ nombre: 'Rifa Navideña', fechaSorteo: '2027-01-30', autorizacion: null, descripcion: null });
  });

  it('con boletas entregadas bloquea la autorización y avisa', async () => {
    fixture.componentRef.setInput('conBoletas', true);
    fixture.componentRef.setInput('inicial', { nombre: 'Rifa', fechaSorteo: '2027-01-30', autorizacion: 'Aut. 1' });
    await fixture.whenStable();
    expect(raiz().querySelector<HTMLInputElement>('#rifa-autorizacion')!.disabled).toBe(true);
    expect(raiz().textContent).toContain('Las boletas ya impresas no cambian');
  });
});
