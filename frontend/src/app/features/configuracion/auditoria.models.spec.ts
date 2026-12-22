import { etiquetaAccion, resumirDetalle } from './auditoria.models';

describe('auditoría', () => {
  it('traduce las acciones y deja legibles las desconocidas', () => {
    expect(etiquetaAccion('BOLETA_ANULADA')).toBe('Boleta anulada');
    expect(etiquetaAccion('ALGO_NUEVO')).toBe('Algo nuevo');
  });

  it('muestra el valor anterior y el nuevo de una edición', () => {
    expect(resumirDetalle({ campos: ['nombre'], antes: { nombre: 'A' }, despues: { nombre: 'B' } })).toBe('Nombre: A → B');
  });

  it('omite los identificadores internos', () => {
    expect(resumirDetalle({ rifaId: 3, numero: 2, motivo: 'Dañada' })).toBe('Número: 2 · Motivo: Dañada');
  });
});
