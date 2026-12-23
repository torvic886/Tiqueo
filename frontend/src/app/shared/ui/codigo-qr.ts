import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import qrcode from 'qrcode-generator';

/** Margen blanco que pide la norma alrededor del código, en módulos. */
const MARGEN = 4;

/** Dibuja un código QR en este equipo, sin internet. */
@Component({
  selector: 'tq-codigo-qr',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styles: `
    :host { display: block; width: 184px; }
    svg { display: block; width: 100%; background: #fff; border: var(--qr-borde, 1px solid var(--color-borde)); border-radius: 10px; }
  `,
  template: `
    <svg [attr.viewBox]="dibujo().caja" shape-rendering="crispEdges" role="img" [attr.aria-label]="descripcion()">
      <path [attr.d]="dibujo().trazo" fill="#000" />
    </svg>
  `,
})
export class CodigoQr {
  readonly texto = input.required<string>();
  readonly descripcion = input.required<string>();

  protected readonly dibujo = computed(() => {
    const qr = qrcode(0, 'M');
    // Con solo mayúsculas, dígitos y algunos signos el código queda más pequeño, como el de la boleta impresa.
    qr.addData(this.texto(), /^[0-9A-Z $%*+\-./:]+$/.test(this.texto()) ? 'Alphanumeric' : 'Byte');
    qr.make();
    const n = qr.getModuleCount();
    let trazo = '';
    for (let fila = 0; fila < n; fila++) {
      for (let columna = 0; columna < n; columna++) {
        if (qr.isDark(fila, columna)) {
          trazo += `M${columna + MARGEN} ${fila + MARGEN}h1v1h-1z`;
        }
      }
    }
    return { caja: `0 0 ${n + 2 * MARGEN} ${n + 2 * MARGEN}`, trazo };
  });
}
