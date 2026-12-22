import { EstadoImpresora } from './impresion.models';
import { resumir } from './impresora.store';

const LISTA: EstadoImpresora = { situacion: 'LISTA', impresora: 'XP-N160II', detalle: null, simulacion: false, enCola: 0, fallidas: 0 };

describe('Indicador de la impresora (RF-PRN-06 y 08)', () => {
  it('distingue lista, simulación, problema y agente sin conexión', () => {
    expect(resumir(LISTA)).toMatchObject({ tono: 'ok', texto: 'Lista' });
    expect(resumir({ ...LISTA, simulacion: true })).toMatchObject({ tono: 'aviso', texto: 'Simulación' });
    expect(resumir({ ...LISTA, situacion: 'CON_PROBLEMA', detalle: 'Sin papel.' })).toMatchObject({ tono: 'error', detalle: 'Sin papel.' });
    expect(resumir({ ...LISTA, situacion: 'SIN_AGENTE', detalle: 'No responde.', enCola: 3 })).toMatchObject({
      tono: 'error', detalle: 'No responde. 3 boletas en cola.',
    });
    expect(resumir(null).tono).toBe('gris');
  });
});
