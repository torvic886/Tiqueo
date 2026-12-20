import { Pipe, PipeTransform } from '@angular/core';

import { formatearTelefono } from './formato';

@Pipe({ name: 'telefono' })
export class TelefonoPipe implements PipeTransform {
  transform(valor: string | null | undefined): string {
    return formatearTelefono(valor);
  }
}
