import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { ImpresionApi } from './impresion.api';
import { EstadoImpresora } from './impresion.models';

const INTERVALO_MS = 5000;

export interface ResumenImpresora {
  tono: 'gris' | 'ok' | 'aviso' | 'error';
  texto: string;
  detalle: string;
  fallidas: number;
}

/** Estado de la impresora para la barra superior y las pantallas (RF-PRN-06 y 08). */
@Injectable({ providedIn: 'root' })
export class ImpresoraStore {
  private readonly api = inject(ImpresionApi);
  private readonly _estado = signal<EstadoImpresora | null>(null);

  readonly estado = this._estado.asReadonly();
  readonly resumen = computed(() => resumir(this._estado()));

  async recargar(): Promise<void> {
    try {
      this._estado.set(await firstValueFrom(this.api.estado()));
    } catch {
      this._estado.set(null);
    }
  }

  /** Consulta cada pocos segundos mientras la pantalla esté a la vista y {@code activa()}. */
  vigilar(destruir: DestroyRef, activa: () => boolean): void {
    const consultar = () => {
      if (!document.hidden && activa()) {
        void this.recargar();
      }
    };
    consultar();
    const reloj = setInterval(consultar, INTERVALO_MS);
    destruir.onDestroy(() => clearInterval(reloj));
  }
}

export function resumir(e: EstadoImpresora | null): ResumenImpresora {
  if (!e) {
    return { tono: 'gris', texto: 'Impresora', detalle: 'No se conoce el estado de la impresora.', fallidas: 0 };
  }
  const { fallidas, enCola } = e;
  const espera = enCola === 0 ? '' : enCola === 1 ? ' 1 boleta en cola.' : ` ${enCola} boletas en cola.`;
  const sinResolver = fallidas === 0 ? '' : fallidas === 1 ? ' 1 fallida.' : ` ${fallidas} fallidas.`;
  const detalle = (e.detalle ?? (e.simulacion ? 'Modo simulación: las boletas no salen en papel.' : `${e.impresora}: lista.`)) + espera + sinResolver;
  switch (e.situacion) {
    case 'SIN_AGENTE':
      return { tono: 'error', texto: 'Sin conexión', detalle, fallidas };
    case 'SIN_ELEGIR':
      return { tono: 'aviso', texto: 'Sin impresora', detalle, fallidas };
    case 'CON_PROBLEMA':
      return { tono: 'error', texto: 'Revisar impresora', detalle, fallidas };
    case 'LISTA':
      return { tono: e.simulacion ? 'aviso' : 'ok', texto: e.simulacion ? 'Simulación' : enCola ? 'Imprimiendo' : 'Lista', detalle, fallidas };
  }
}
