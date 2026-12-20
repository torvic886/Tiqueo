import { Directive, inject } from '@angular/core';
import { NgControl } from '@angular/forms';

import { soloDigitos } from './formato';

/**
 * Campo numérico como cédula o teléfono: al escribir o pegar se quitan puntos, espacios y guiones
 * (RN-CLI-01). Abre el teclado numérico en el celular. El `maxlength` del campo debe dejar espacio para los
 * separadores pegados ("310 555-0101"): la longitud real la valida el formulario.
 */
@Directive({
  selector: 'input[tqSoloDigitos]',
  host: {
    inputmode: 'numeric',
    autocomplete: 'off',
    '(input)': 'limpiar($event)',
  },
})
export class SoloDigitosDirective {
  private readonly control = inject(NgControl, { optional: true, self: true });

  protected limpiar(evento: Event): void {
    const entrada = evento.target as HTMLInputElement;
    const limpio = soloDigitos(entrada.value);
    if (limpio !== entrada.value) {
      entrada.value = limpio;
      this.control?.control?.setValue(limpio);
    }
  }
}
