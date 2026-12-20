import { formatearTelefono, soloDigitos } from './formato';

describe('formato', () => {
  it('agrupa el teléfono para leerlo', () => {
    expect(formatearTelefono('3001234567')).toBe('300 123 4567');
    expect(formatearTelefono('6012345')).toBe('601 2345');
    expect(formatearTelefono(null)).toBe('');
  });

  it('deja solo los dígitos de una cédula o un teléfono pegados con separadores', () => {
    expect(soloDigitos('1.098.765-432')).toBe('1098765432');
    expect(soloDigitos('(300) 123 45-67')).toBe('3001234567');
  });
});
