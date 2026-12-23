import { cambiarNombre, camposDe, contarActualizaciones, decidir, errorDeArchivo, OMITIR_TODAS, seActualiza, textoImportar } from './importacion.models';

describe('Decisiones de la importación', () => {
  it('por defecto no actualiza nada', () => {
    expect(seActualiza(OMITIR_TODAS, 14)).toBe(false);
    expect(contarActualizaciones(OMITIR_TODAS, 18)).toBe(0);
  });

  it('acepta una fila y permite arrepentirse', () => {
    const una = decidir(OMITIR_TODAS, 14, true);
    expect(seActualiza(una, 14)).toBe(true);
    expect(seActualiza(una, 15)).toBe(false);
    expect(contarActualizaciones(una, 18)).toBe(1);
    expect(contarActualizaciones(decidir(una, 14, false), 18)).toBe(0);
  });

  it('actualiza todas menos las que se omiten', () => {
    const d = decidir({ actualizarTodas: true, excepciones: new Set() }, 14, false);
    expect(seActualiza(d, 14)).toBe(false);
    expect(seActualiza(d, 15)).toBe(true);
    expect(contarActualizaciones(d, 18)).toBe(17);
  });

  it('describe lo que se va a importar', () => {
    expect(textoImportar(231, 1)).toBe('Importar 231 nuevas y 1 actualización');
    expect(textoImportar(1, 0)).toBe('Importar 1 nueva');
    expect(textoImportar(0, 0)).toBe('Nada para importar');
  });

  it('pide el nombre en una columna o en dos, y conserva la elegida al cambiar', () => {
    expect(camposDe(true).map((c) => c.campo)).toEqual(['cedula', 'nombreCompleto', 'telefono', 'autorizacion']);
    expect(camposDe(false).map((c) => c.campo)).toEqual(['cedula', 'nombres', 'apellidos', 'telefono', 'autorizacion']);
    const dos = cambiarNombre({ cedula: 1, nombreCompleto: 0 }, false);
    expect(dos).toEqual({ cedula: 1, nombres: 0, nombreCompleto: null });
    expect(cambiarNombre({ ...dos, apellidos: 3 }, true)).toEqual({ cedula: 1, nombreCompleto: 0, nombres: null, apellidos: null });
  });

  it('avisa antes de subir un archivo que no sirve', () => {
    expect(errorDeArchivo({ name: 'clientes.XLS', size: 100 })).toBeNull();
    expect(errorDeArchivo({ name: 'clientes.csv', size: 100 })).toContain('.xlsx');
    expect(errorDeArchivo({ name: 'clientes.xlsx', size: 11 * 1024 * 1024 })).toContain('10 MB');
  });
});
