import { normalizar } from './busqueda-universal';

describe('normalizar', () => {
  it('ignora tildes y mayúsculas', () => {
    expect(normalizar(' Auditoría ')).toBe('auditoria');
  });
});
