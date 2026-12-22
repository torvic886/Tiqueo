import { HttpClient } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export interface FallaRespaldo {
  momento: string;
  mensaje: string;
}

/** Aviso para el administrador cuando el último respaldo falló (05_FLUJOS §F9). */
@Injectable({ providedIn: 'root' })
export class AvisoRespaldoStore {
  private readonly http = inject(HttpClient);
  private readonly _falla = signal<FallaRespaldo | null>(null);

  readonly falla = this._falla.asReadonly();

  async recargar(): Promise<void> {
    try {
      this._falla.set((await firstValueFrom(this.http.get<{ falla: FallaRespaldo | null }>('/api/respaldos/aviso'))).falla);
    } catch {
      // El interceptor ya avisó; se conserva lo último que se supo.
    }
  }
}
