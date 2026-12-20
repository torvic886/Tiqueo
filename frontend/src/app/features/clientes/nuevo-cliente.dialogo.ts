import { ChangeDetectionStrategy, Component, inject, input, model, output, signal } from '@angular/core';
import { Dialog } from 'primeng/dialog';
import { firstValueFrom } from 'rxjs';

import { problemaDe } from '../../core/models/api';
import { ClienteFormulario } from './cliente-formulario';
import { ClientesApi } from './clientes.api';
import { DatosClienteForm, FichaCliente, NuevoCliente } from './clientes.models';

/**
 * Diálogo para registrar un cliente (RF-CLI-01). Se reutilizará en Generar (RF-GEN-03), con la cédula ya
 * digitada como dato inicial.
 */
@Component({
  selector: 'tq-nuevo-cliente-dialogo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Dialog, ClienteFormulario],
  template: `
    <p-dialog header="Nuevo cliente" [(visible)]="visible" [modal]="true" [draggable]="false"
              [style]="{ width: 'min(560px, 96vw)' }" (onHide)="limpiar()">
      @if (visible()) {
        <tq-cliente-formulario modo="nuevo" [inicial]="inicial()" [enviando]="enviando()"
                               [erroresServidor]="errores()" [mensajeError]="mensaje()"
                               (guardar)="registrar($event)" (cancelar)="visible.set(false)" />
      }
    </p-dialog>
  `,
})
export class NuevoClienteDialogo {
  private readonly api = inject(ClientesApi);

  readonly visible = model(false);
  readonly inicial = input<Partial<DatosClienteForm> | null>(null);
  readonly registrado = output<FichaCliente>();

  protected readonly enviando = signal(false);
  protected readonly errores = signal<Record<string, string>>({});
  protected readonly mensaje = signal<string | null>(null);

  protected async registrar(datos: NuevoCliente): Promise<void> {
    this.enviando.set(true);
    this.errores.set({});
    this.mensaje.set(null);
    try {
      const ficha = await firstValueFrom(this.api.registrar(datos));
      this.visible.set(false);
      this.registrado.emit(ficha);
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.codigo === 'VALIDACION' && problema.errores) {
        this.errores.set(Object.fromEntries(problema.errores.map((err) => [err.campo, err.mensaje])));
      } else if (problema.codigo === 'CEDULA_DUPLICADA') {
        this.errores.set({ cedula: problema.detail });
      } else if (problema.status !== 0 && problema.status < 500) {
        this.mensaje.set(problema.detail);
      }
    } finally {
      this.enviando.set(false);
    }
  }

  protected limpiar(): void {
    this.errores.set({});
    this.mensaje.set(null);
  }
}
