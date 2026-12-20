/** Formatos de presentación comunes (RNF-04: fechas dd/mm/aaaa y hora de 24 horas en Colombia). */

export const ZONA_COLOMBIA = '-0500';
export const FORMATO_FECHA = 'dd/MM/yyyy';
export const FORMATO_FECHA_HORA = 'dd/MM/yyyy HH:mm';

/** Teléfono en grupos legibles: 3001234567 → "300 123 4567"; 6012345 → "601 2345". */
export function formatearTelefono(telefono: string | null | undefined): string {
  const digitos = (telefono ?? '').replace(/\D/g, '');
  if (digitos.length === 10) {
    return `${digitos.slice(0, 3)} ${digitos.slice(3, 6)} ${digitos.slice(6)}`;
  }
  if (digitos.length > 4) {
    return `${digitos.slice(0, digitos.length - 4)} ${digitos.slice(-4)}`;
  }
  return digitos;
}

/** Quita lo que no es dígito: así se digitan cédulas y teléfonos (RN-CLI-01). */
export function soloDigitos(valor: string | null | undefined): string {
  return (valor ?? '').replace(/\D/g, '');
}
