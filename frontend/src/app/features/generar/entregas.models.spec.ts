import { numeroBoleta, rangoBoletas } from './entregas.models';

describe('formato de números de boleta (RN-NUM-04)', () => {
  it('usa 6 cifras y no recorta números más grandes', () => {
    expect(numeroBoleta(1)).toBe('000001');
    expect(numeroBoleta(101)).toBe('000101');
    expect(numeroBoleta(1234567)).toBe('1234567');
  });

  it('muestra un solo número o un rango', () => {
    expect(rangoBoletas(7, 7)).toBe('000007');
    expect(rangoBoletas(101, 105)).toBe('000101 – 000105');
  });
});
