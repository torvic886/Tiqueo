import { ComponentFixture, TestBed } from '@angular/core/testing';
import { providePrimeNG } from 'primeng/config';

import { ClienteFormulario } from './cliente-formulario';
import { NuevoCliente } from './clientes.models';

/** Regla crítica C-13 en el frontend: cédula de 4 a 10 dígitos y teléfono de 7 a 10 (RN-CLI-01 y 02). */
describe('ClienteFormulario', () => {
  let fixture: ComponentFixture<ClienteFormulario>;
  let emitido: NuevoCliente | null;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [ClienteFormulario],
      providers: [providePrimeNG({ theme: 'none' })],
    });
    fixture = TestBed.createComponent(ClienteFormulario);
    emitido = null;
    fixture.componentInstance.guardar.subscribe((datos) => (emitido = datos));
    await fixture.whenStable();
  });

  const raiz = () => fixture.nativeElement as HTMLElement;

  function escribir(id: string, valor: string): void {
    const entrada = raiz().querySelector<HTMLInputElement>(`#${id}`)!;
    entrada.value = valor;
    entrada.dispatchEvent(new Event('input'));
  }

  async function enviar(): Promise<void> {
    raiz().querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
  }

  it('no envía datos inválidos y muestra el error junto a cada campo', async () => {
    escribir('cli-cedula', '123');
    escribir('cli-telefono', '12345');
    await enviar();

    expect(emitido).toBeNull();
    const texto = raiz().textContent ?? '';
    expect(texto).toContain('La cédula debe tener de 4 a 10 dígitos.');
    expect(texto).toContain('Escriba los nombres.');
    expect(texto).toContain('El teléfono debe tener de 7 a 10 dígitos.');
  });

  it('quita puntos y espacios al digitar y envía los nombres sin espacios sobrantes', async () => {
    escribir('cli-cedula', '1.098.765.432');
    escribir('cli-nombres', '  Juan   Carlos ');
    escribir('cli-apellidos', 'Pérez');
    escribir('cli-telefono', '300 123-4567');
    await enviar();

    expect(emitido).toEqual({
      cedula: '1098765432',
      nombres: 'Juan Carlos',
      apellidos: 'Pérez',
      telefono: '3001234567',
      autorizaDatos: false,
    });
  });

  it('rechaza una cédula de 11 dígitos', async () => {
    escribir('cli-cedula', '12345678901');
    escribir('cli-nombres', 'Ana');
    escribir('cli-apellidos', 'Torres');
    escribir('cli-telefono', '3001234567');
    await enviar();

    expect(emitido).toBeNull();
  });

  it('muestra los errores que devuelve el servidor', async () => {
    fixture.componentRef.setInput('erroresServidor', { cedula: 'Ya existe un cliente con esa cédula.' });
    await fixture.whenStable();

    expect(raiz().textContent).toContain('Ya existe un cliente con esa cédula.');
  });

  it('solo en modo nuevo pide la autorización de datos', async () => {
    expect(raiz().querySelector('#cli-autoriza')).not.toBeNull();
    fixture.componentRef.setInput('modo', 'editar');
    await fixture.whenStable();
    expect(raiz().querySelector('#cli-autoriza')).toBeNull();
  });
});
