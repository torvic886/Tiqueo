import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** Mismas reglas que el backend (AutenticacionService y AuthDtos). */
export const PATRON_USUARIO = /^\s*[A-Za-z0-9._-]{3,40}\s*$/;
export const PASSWORD_MINIMA = 8;

/** El grupo debe tener dos campos iguales (contraseña y confirmación). */
export function coinciden(campo: string, confirmacion: string): ValidatorFn {
  return (grupo: AbstractControl): ValidationErrors | null => {
    const a = grupo.get(campo)?.value;
    const b = grupo.get(confirmacion)?.value;
    return a && b && a !== b ? { noCoinciden: true } : null;
  };
}
