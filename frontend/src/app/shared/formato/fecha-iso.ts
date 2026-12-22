/** Convierte entre la fecha del calendario (Date local) y la fecha ISO del backend ("2027-01-30"). */
export function aIso(fecha: Date | null): string | null {
  if (!fecha) {
    return null;
  }
  const mes = String(fecha.getMonth() + 1).padStart(2, '0');
  const dia = String(fecha.getDate()).padStart(2, '0');
  return `${fecha.getFullYear()}-${mes}-${dia}`;
}

export function deIso(iso: string | null | undefined): Date | null {
  if (!iso) {
    return null;
  }
  const [anio, mes, dia] = iso.split('-').map(Number);
  return new Date(anio, mes - 1, dia);
}
