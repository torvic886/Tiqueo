import { Ganador, PremioSorteo, siguientePremio, tonoDe } from './sorteo.models';

const premio = (id: number, boletas: number, ganador: Ganador | null = null): PremioSorteo =>
  ({ id, orden: id, nombre: `Premio ${id}`, boletas, ganador });

describe('sorteo.models', () => {
  it('ofrece el primer premio sin ganador que tenga boletas', () => {
    expect(siguientePremio([premio(1, 3, {} as Ganador), premio(2, 0), premio(3, 5)])?.id).toBe(3);
    expect(siguientePremio([premio(1, 3, {} as Ganador), premio(2, 0)])).toBeNull();
  });

  it('distingue devolver a la urna de rechazar', () => {
    expect(tonoDe('VALIDA')).toBe('ok');
    expect(tonoDe('OTRO_PREMIO')).toBe('pend');
    expect(tonoDe('FIRMA_INVALIDA')).toBe('err');
    expect(tonoDe('COPIA_SUPERADA')).toBe('err');
  });
});
