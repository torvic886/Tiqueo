import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, OnInit, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { LucideUserPlus } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { SelectButton } from 'primeng/selectbutton';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { firstValueFrom } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { problemaDe, Rol } from '../../core/models/api';
import { PASSWORD_MINIMA, PATRON_USUARIO } from '../auth/validadores';
import { FORMATO_FECHA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { UsuariosApi, VistaUsuario } from './usuarios.api';

type Dialogo = { tipo: 'nuevo' } | { tipo: 'editar'; usuario: VistaUsuario } | { tipo: 'password'; usuario: VistaUsuario };

/** Usuarios de Tiqueo (RF-SEG-03 y 04): crear, editar rol y estado, y restablecer la contraseña. */
@Component({
  selector: 'tq-usuarios-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, ReactiveFormsModule, Button, Dialog, InputText, Message, SelectButton, ToggleSwitch, LucideUserPlus,
    EsqueletoTabla],
  templateUrl: './usuarios.page.html',
  styleUrl: './usuarios.page.css',
})
export class UsuariosPage implements OnInit {
  private readonly api = inject(UsuariosApi);
  private readonly avisos = inject(MessageService);
  private readonly fb = inject(NonNullableFormBuilder);
  protected readonly auth = inject(AuthStore);

  protected readonly formatoFecha = FORMATO_FECHA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly minima = PASSWORD_MINIMA;
  protected readonly roles: { etiqueta: string; valor: Rol }[] = [
    { etiqueta: 'Operador', valor: 'OPE' },
    { etiqueta: 'Administrador', valor: 'ADM' },
  ];

  protected readonly usuarios = signal<VistaUsuario[] | null>(null);
  protected readonly dialogo = signal<Dialogo | null>(null);
  /** Usuario sobre el que actúa el diálogo de edición o de contraseña. */
  protected readonly usuarioDialogo = computed(() => {
    const d = this.dialogo();
    return d && d.tipo !== 'nuevo' ? d.usuario : null;
  });
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly formNuevo = this.fb.group({
    nombreCompleto: ['', [Validators.required, Validators.maxLength(120)]],
    usuario: ['', [Validators.required, Validators.pattern(PATRON_USUARIO)]],
    rol: this.fb.control<Rol>('OPE'),
    passwordTemporal: ['', [Validators.required, Validators.minLength(PASSWORD_MINIMA)]],
  });

  protected readonly formEditar = this.fb.group({
    nombreCompleto: ['', [Validators.required, Validators.maxLength(120)]],
    rol: this.fb.control<Rol>('OPE'),
    activo: [true],
  });

  protected readonly formPassword = this.fb.group({
    passwordTemporal: ['', [Validators.required, Validators.minLength(PASSWORD_MINIMA)]],
  });

  ngOnInit(): void {
    void this.cargar();
  }

  protected esYo(u: VistaUsuario): boolean {
    return u.id === this.auth.usuario()?.id;
  }

  protected abrirNuevo(): void {
    this.formNuevo.reset({ nombreCompleto: '', usuario: '', rol: 'OPE', passwordTemporal: generarTemporal() });
    this.abrir({ tipo: 'nuevo' });
  }

  protected abrirEditar(usuario: VistaUsuario): void {
    this.formEditar.reset({ nombreCompleto: usuario.nombreCompleto, rol: usuario.rol, activo: usuario.activo });
    if (this.esYo(usuario)) {
      this.formEditar.controls.rol.disable();
      this.formEditar.controls.activo.disable();
    } else {
      this.formEditar.controls.rol.enable();
      this.formEditar.controls.activo.enable();
    }
    this.abrir({ tipo: 'editar', usuario });
  }

  protected abrirPassword(usuario: VistaUsuario): void {
    this.formPassword.reset({ passwordTemporal: generarTemporal() });
    this.abrir({ tipo: 'password', usuario });
  }

  protected cerrar(): void {
    this.dialogo.set(null);
  }

  protected generarOtra(form: 'nuevo' | 'password'): void {
    const control = form === 'nuevo' ? this.formNuevo.controls.passwordTemporal : this.formPassword.controls.passwordTemporal;
    control.setValue(generarTemporal());
  }

  protected async crear(): Promise<void> {
    if (this.formNuevo.invalid) {
      this.formNuevo.markAllAsTouched();
      return;
    }
    const datos = this.formNuevo.getRawValue();
    await this.enviar(this.api.crear(datos), `Usuario ${datos.usuario.trim().toLowerCase()} creado`,
      `Entregue la contraseña temporal al usuario; deberá cambiarla al entrar.`);
  }

  protected async guardarEdicion(usuario: VistaUsuario): Promise<void> {
    if (this.formEditar.invalid) {
      this.formEditar.markAllAsTouched();
      return;
    }
    const valor = this.formEditar.getRawValue();
    await this.enviar(this.api.actualizar(usuario.id, { ...valor, version: usuario.version }), 'Cambios guardados');
  }

  protected async restablecer(usuario: VistaUsuario): Promise<void> {
    if (this.formPassword.invalid) {
      this.formPassword.markAllAsTouched();
      return;
    }
    await this.enviar(this.api.restablecerPassword(usuario.id, this.formPassword.getRawValue().passwordTemporal),
      'Contraseña restablecida', 'Deberá cambiarla al entrar.');
  }

  private abrir(dialogo: Dialogo): void {
    this.error.set(null);
    this.dialogo.set(dialogo);
  }

  private async enviar(accion: ReturnType<UsuariosApi['crear']>, resumen: string, detalle?: string): Promise<void> {
    if (this.enviando()) {
      return;
    }
    this.enviando.set(true);
    this.error.set(null);
    try {
      await firstValueFrom(accion);
      this.dialogo.set(null);
      this.avisos.add({ severity: 'success', summary: resumen, detail: detalle, key: 'global', life: 6000 });
      await this.cargar();
    } catch (e) {
      const problema = problemaDe(e);
      if (problema.status !== 0 && problema.status < 500) {
        this.error.set(problema.errores?.[0]?.mensaje ?? problema.detail);
      }
    } finally {
      this.enviando.set(false);
    }
  }

  private async cargar(): Promise<void> {
    try {
      this.usuarios.set(await firstValueFrom(this.api.listar()));
    } catch {
      this.usuarios.set([]);
    }
  }
}

/** Contraseña temporal legible para dictar o anotar: sin letras que se confunden (l, 1, O, 0). */
function generarTemporal(): string {
  const letras = 'abcdefghjkmnpqrstuvwxyz';
  const digitos = '23456789';
  const azar = new Uint32Array(8);
  crypto.getRandomValues(azar);
  const parte = (alfabeto: string, desde: number, n: number) =>
    Array.from(azar.slice(desde, desde + n), (v) => alfabeto[v % alfabeto.length]).join('');
  return `${parte(letras, 0, 4)}-${parte(digitos, 4, 4)}`;
}
