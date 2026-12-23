import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  input,
  numberAttribute,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { LucidePrinter, LucideTicket, LucideUserPlus } from '@lucide/angular';
import { ConfirmationService, MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { Checkbox } from 'primeng/checkbox';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { Skeleton } from 'primeng/skeleton';
import { firstValueFrom } from 'rxjs';

import { ImpresionApi } from '../../core/impresora/impresion.api';
import { terminado } from '../../core/impresora/impresion.models';
import { ImpresoraStore } from '../../core/impresora/impresora.store';
import { problemaDe } from '../../core/models/api';
import { RifaActivaStore } from '../../core/rifas/rifa-activa.store';
import { RifasApi, urlImagenPremio } from '../../core/rifas/rifas.api';
import { Premio } from '../../core/rifas/rifas.models';
import { FORMATO_FECHA_HORA, formatearTelefono, soloDigitos, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { SoloDigitosDirective } from '../../shared/formato/solo-digitos.directive';
import { ClienteFormulario, PATRON_CEDULA } from '../clientes/cliente-formulario';
import { ClientesApi } from '../clientes/clientes.api';
import { FichaCliente, NuevoCliente } from '../clientes/clientes.models';
import { ConfiguracionApi } from '../configuracion/configuracion.api';
import { BoletaReimprimible, ReimprimirDialogo } from '../impresion/reimprimir.dialogo';
import { EntregasApi } from './entregas.api';
import {
  BADGE_IMPRESION,
  ConteoBoletas,
  DetalleEntrega,
  ETIQUETA_IMPRESION,
  numeroBoleta,
  rangoBoletas,
  ResumenEntrega,
} from './entregas.models';

/** Momento del flujo F1 (05_FLUJOS). */
type Paso = 'cedula' | 'buscando' | 'nuevo' | 'sinAutorizacion' | 'listo';

/** Si no se pudo leer el ajuste de Configuración → General (RF-GEN-06). */
const CONFIRMAR_MAYOR_A = 20;
const CANTIDADES_RAPIDAS = [1, 2, 5, 10];
const CLAVE_ULTIMO_PREMIO = 'tiqueo.ultimo-premio';
const INTERVALO_SEGUIMIENTO_MS = 1500;

/**
 * Generar boletas (RF-GEN, flujo F1): la pantalla del mostrador. Se opera completa con teclado:
 * cédula + Enter, cantidad + Enter. F2 vuelve a la cédula, F9 genera, Esc cancela y 1-9 elige el premio.
 */
@Component({
  selector: 'tq-generar-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    FormsModule,
    ReactiveFormsModule,
    RouterLink,
    Button,
    Checkbox,
    ConfirmDialog,
    InputText,
    Message,
    Skeleton,
    ClienteFormulario,
    ReimprimirDialogo,
    SoloDigitosDirective,
    LucidePrinter,
    LucideTicket,
    LucideUserPlus,
  ],
  providers: [ConfirmationService],
  templateUrl: './generar.page.html',
  styleUrl: './generar.page.css',
  host: { '(document:keydown)': 'teclado($event)' },
})
export class GenerarPage {
  private readonly rifasApi = inject(RifasApi);
  private readonly clientesApi = inject(ClientesApi);
  private readonly entregasApi = inject(EntregasApi);
  private readonly impresionApi = inject(ImpresionApi);
  protected readonly impresora = inject(ImpresoraStore);
  private readonly confirmar = inject(ConfirmationService);
  private readonly avisos = inject(MessageService);
  private readonly router = inject(Router);
  protected readonly rifaActiva = inject(RifaActivaStore);

  /** /?cliente=ID: cliente elegido en la búsqueda Ctrl+K. Se usa el id para no poner la cédula en la dirección. */
  readonly clienteElegido = input(null, { alias: 'cliente', transform: (v: unknown) => (v == null ? null : numberAttribute(v)) });

  protected readonly numero = numeroBoleta;
  protected readonly urlImagen = urlImagenPremio;
  protected readonly rango = rangoBoletas;
  protected readonly telefono = formatearTelefono;
  protected readonly etiquetaImpresion = ETIQUETA_IMPRESION;
  protected readonly badgeImpresion = BADGE_IMPRESION;
  protected readonly cantidadesRapidas = CANTIDADES_RAPIDAS;
  protected readonly formatoFechaHora = FORMATO_FECHA_HORA;
  protected readonly zona = ZONA_COLOMBIA;

  private readonly campoCedula = viewChild<ElementRef<HTMLInputElement>>('campoCedula');
  private readonly campoCantidad = viewChild<ElementRef<HTMLInputElement>>('campoCantidad');

  protected readonly cedula = new FormControl('', { nonNullable: true });
  /** Se digita como texto (solo dígitos); {@link valorCantidad} lo convierte. */
  protected readonly cantidad = new FormControl('1', { nonNullable: true, validators: [Validators.required, Validators.pattern(/^[1-9]\d*$/)] });
  private readonly cantidadTexto = signal('1');
  /** Por encima de esta cantidad se pide confirmar, por si fue un error al digitar. */
  private readonly confirmarMayorA = signal(CONFIRMAR_MAYOR_A);
  protected readonly valorCantidad = computed(() => Number(this.cantidadTexto()) || 0);

  protected readonly paso = signal<Paso>('cedula');
  protected readonly errorCedula = signal<string | null>(null);
  protected readonly cliente = signal<FichaCliente | null>(null);
  protected readonly conteo = signal<ConteoBoletas | null>(null);
  protected readonly autoriza = signal(false);

  protected readonly premios = signal<Premio[] | null>(null);
  protected readonly premioId = signal<number | null>(null);
  protected readonly premio = computed(() => this.premios()?.find((p) => p.id === this.premioId()) ?? null);

  protected readonly registrando = signal(false);
  protected readonly erroresRegistro = signal<Record<string, string>>({});
  protected readonly mensajeRegistro = signal<string | null>(null);

  protected readonly generando = signal(false);
  protected readonly lote = signal<DetalleEntrega | null>(null);
  protected readonly ultimas = signal<ResumenEntrega[] | null>(null);
  protected readonly siguienteNumero = signal<number | null>(null);

  /** Cuántas boletas del lote ya se imprimieron. */
  protected readonly loteImpresas = computed(
    () => this.lote()?.boletas.filter((b) => b.impresion === 'IMPRESO').length ?? 0,
  );
  /** Las fallidas van primero: en un lote largo quedarían escondidas al final de la lista. */
  protected readonly loteOrdenado = computed(() => {
    const boletas = this.lote()?.boletas ?? [];
    const fallida = (b: (typeof boletas)[number]) => b.impresion === 'FALLIDO';
    return [...boletas.filter(fallida), ...boletas.filter((b) => !fallida(b))];
  });
  protected readonly loteFallidas = computed(() => this.lote()?.boletas.filter((b) => b.impresion === 'FALLIDO') ?? []);
  protected readonly reimprimiendo = signal<readonly BoletaReimprimible[] | null>(null);
  protected readonly resolviendo = signal(false);
  protected readonly loteImpreso = computed(() => {
    const lote = this.lote();
    return lote !== null && lote.boletas.every((b) => b.impresion === 'IMPRESO');
  });

  protected readonly puedeGenerar = computed(
    () => this.paso() === 'listo' && this.cliente() !== null && this.premio() !== null && !this.generando(),
  );

  private seguimiento: ReturnType<typeof setInterval> | null = null;

  constructor() {
    inject(ConfiguracionApi).operacion().subscribe({ next: (o) => this.confirmarMayorA.set(o.confirmarCantidadMayorA), error: () => undefined });
    this.cantidad.valueChanges.subscribe((valor) => this.cantidadTexto.set(valor));
    // Al cambiar la rifa de trabajo: sus premios, sus entregas de hoy y una operación limpia.
    effect(() => {
      const rifa = this.rifaActiva.rifa();
      untracked(() => {
        this.reiniciar();
        this.lote.set(null);
        this.premios.set(null);
        this.ultimas.set(null);
        if (rifa) {
          this.siguienteNumero.set(rifa.ultimoNumero + 1);
          void this.cargarRifa(rifa.id);
        }
      });
    });
    // Va después del efecto anterior, que limpia la operación.
    effect(() => {
      const id = this.clienteElegido();
      if (id !== null && this.rifaActiva.rifa()) {
        untracked(() => void this.traerCliente(id));
      }
    });
    inject(DestroyRef).onDestroy(() => this.detenerSeguimiento());
  }

  // ───────────── cédula y cliente ─────────────

  protected async buscar(): Promise<void> {
    const rifa = this.rifaActiva.rifa();
    if (!rifa || this.paso() === 'buscando') {
      return;
    }
    const cedula = soloDigitos(this.cedula.value);
    if (!cedula && this.loteImpreso()) {
      this.salieronBien(); // Enter responde "Sí" sin soltar el teclado.
      return;
    }
    this.cedula.setValue(cedula);
    if (!PATRON_CEDULA.test(cedula)) {
      this.errorCedula.set('La cédula debe tener entre 4 y 10 dígitos.');
      return;
    }
    this.errorCedula.set(null);
    this.cliente.set(null);
    this.conteo.set(null);
    this.paso.set('buscando');
    try {
      const cliente = await firstValueFrom(this.clientesApi.porCedula(cedula));
      await this.continuarCon(cliente);
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 404) {
        this.erroresRegistro.set({});
        this.mensajeRegistro.set(null);
        this.paso.set('nuevo');
        setTimeout(() => document.querySelector<HTMLInputElement>('#cli-nombres')?.focus());
      } else {
        this.paso.set('cedula');
        this.errorCedula.set(problemaDe(error).detail);
      }
    }
  }

  private async traerCliente(id: number): Promise<void> {
    this.errorCedula.set(null);
    this.paso.set('buscando');
    void this.router.navigate([], { queryParams: {}, replaceUrl: true });
    try {
      const cliente = await firstValueFrom(this.clientesApi.ficha(id));
      this.cedula.setValue(cliente.cedula);
      await this.continuarCon(cliente);
    } catch (error) {
      this.paso.set('cedula');
      this.errorCedula.set(problemaDe(error).detail);
    }
  }

  /** Cliente nuevo registrado sin salir de la pantalla (RF-GEN-03). */
  protected async registrar(datos: NuevoCliente): Promise<void> {
    this.registrando.set(true);
    this.mensajeRegistro.set(null);
    try {
      const cliente = await firstValueFrom(this.clientesApi.registrar(datos));
      this.avisos.add({ severity: 'success', summary: 'Cliente registrado', detail: `${cliente.nombres} ${cliente.apellidos}`, key: 'global' });
      this.cedula.setValue(cliente.cedula);
      await this.continuarCon(cliente);
    } catch (error) {
      const problema = problemaDe(error);
      const porCampo: Record<string, string> = {};
      for (const e of problema.errores ?? []) {
        porCampo[e.campo] = e.mensaje;
      }
      this.erroresRegistro.set(porCampo);
      this.mensajeRegistro.set(problema.errores?.length ? null : problema.detail);
    } finally {
      this.registrando.set(false);
    }
  }

  /** Cliente identificado: inactivo → ¿activarlo? (RF-GEN-04); sin autorización → pedirla (RF-GEN-12). */
  private async continuarCon(cliente: FichaCliente): Promise<void> {
    this.cliente.set(cliente);
    if (!cliente.activo) {
      this.paso.set('cedula');
      this.confirmar.confirm({
        header: 'Cliente inactivo',
        message: `${cliente.nombres} ${cliente.apellidos} está inactivo. ¿Desea activarlo?`,
        acceptLabel: 'Activar y continuar',
        rejectLabel: 'Cancelar',
        rejectButtonProps: { severity: 'secondary', text: true },
        accept: () => void this.activar(cliente),
        reject: () => this.reiniciar(),
      });
      return;
    }
    if (!cliente.autorizaDatosEn) {
      this.autoriza.set(false);
      this.paso.set('sinAutorizacion');
      return;
    }
    await this.listo(cliente);
  }

  private async activar(cliente: FichaCliente): Promise<void> {
    try {
      const activo = await firstValueFrom(this.clientesApi.activar(cliente.id));
      this.avisos.add({ severity: 'success', summary: 'Cliente activado', detail: `${activo.nombres} ${activo.apellidos}`, key: 'global' });
      await this.continuarCon(activo);
    } catch (error) {
      this.avisos.add({ severity: 'error', summary: 'No se pudo activar', detail: problemaDe(error).detail, key: 'global' });
      this.reiniciar();
    }
  }

  protected async autorizar(): Promise<void> {
    const cliente = this.cliente();
    if (!cliente || !this.autoriza()) {
      return;
    }
    try {
      await this.listo(await firstValueFrom(this.clientesApi.autorizarDatos(cliente.id)));
    } catch (error) {
      this.avisos.add({ severity: 'error', summary: 'No se pudo registrar', detail: problemaDe(error).detail, key: 'global' });
    }
  }

  private async listo(cliente: FichaCliente): Promise<void> {
    const rifa = this.rifaActiva.rifa();
    this.cliente.set(cliente);
    this.paso.set('listo');
    this.cantidad.setValue('1');
    this.enfocarCantidad();
    if (rifa) {
      try {
        this.conteo.set(await firstValueFrom(this.entregasApi.conteo(cliente.id, rifa.id)));
      } catch {
        this.conteo.set(null);
      }
    }
  }

  // ───────────── premio y cantidad ─────────────

  protected elegirPremio(id: number): void {
    this.premioId.set(id);
    const rifa = this.rifaActiva.rifa();
    if (rifa) {
      localStorage.setItem(`${CLAVE_ULTIMO_PREMIO}.${rifa.id}`, String(id));
    }
  }

  protected cantidadRapida(valor: number): void {
    this.cantidad.setValue(String(valor));
    this.campoCantidad()?.nativeElement.focus();
  }

  // ───────────── generar ─────────────

  protected solicitarGenerar(): void {
    const cantidad = this.valorCantidad();
    if (!this.puedeGenerar()) {
      return;
    }
    if (this.cantidad.invalid || cantidad < 1) {
      this.cantidad.markAsTouched();
      return;
    }
    if (cantidad > this.confirmarMayorA()) {
      this.confirmar.confirm({
        header: 'Confirmar cantidad',
        message: `¿Seguro que son ${cantidad} boletas?`,
        acceptLabel: 'Sí, generar',
        rejectLabel: 'Corregir',
        rejectButtonProps: { severity: 'secondary', text: true },
        accept: () => void this.generar(cantidad),
        reject: () => this.enfocarCantidad(),
      });
      return;
    }
    void this.generar(cantidad);
  }

  private async generar(cantidad: number): Promise<void> {
    const rifa = this.rifaActiva.rifa();
    const cliente = this.cliente();
    const premio = this.premio();
    if (!rifa || !cliente || !premio || this.generando()) {
      return;
    }
    this.generando.set(true);
    try {
      const entrega = await firstValueFrom(this.entregasApi.entregar(rifa.id, premio.id, cliente.id, cantidad));
      this.lote.set(entrega);
      this.siguienteNumero.set(entrega.numeroHasta + 1);
      this.avisos.add({
        severity: 'success',
        summary: `${cantidad === 1 ? 'Boleta asignada' : `${cantidad} boletas asignadas`}`,
        detail: `${rangoBoletas(entrega.numeroDesde, entrega.numeroHasta)} · ${entrega.cliente}`,
        key: 'global',
      });
      this.reiniciar();
      this.seguir(entrega.id);
      void this.cargarUltimas(rifa.id);
    } catch (error) {
      const problema = problemaDe(error);
      // RN-NUM-03: si falla, no se asignó ningún número.
      this.avisos.add({ severity: 'error', summary: 'No se generaron boletas', detail: problema.detail, key: 'global', life: 8000 });
      if (problema.codigo === 'RIFA_NO_ACTIVA') {
        void this.rifaActiva.recargar();
      }
    } finally {
      this.generando.set(false);
    }
  }

  /** "¿Salieron bien?" → Sí (RF-GEN-09): se cierra el lote y se sigue con el siguiente cliente. */
  protected salieronBien(): void {
    this.lote.set(null);
    this.enfocarCedula();
  }

  protected pedirReimprimir(): void {
    this.reimprimiendo.set(this.lote()?.boletas.filter((b) => b.estado === 'EMITIDA') ?? null);
  }

  protected reimpresas(): void {
    this.reimprimiendo.set(null);
    const lote = this.lote();
    if (lote) {
      this.seguir(lote.id);
    }
    this.enfocarCedula();
  }

  /** Devuelve las fallidas a la cola con su mismo número, o las da por impresas si el papel sí salió (RF-GEN-10). */
  protected async resolverFallidas(accion: 'reintentar' | 'confirmar'): Promise<void> {
    const lote = this.lote();
    if (!lote || this.resolviendo()) {
      return;
    }
    this.resolviendo.set(true);
    try {
      for (const b of this.loteFallidas()) {
        if (b.trabajoId !== null) {
          await firstValueFrom(this.impresionApi[accion](b.trabajoId));
        }
      }
    } catch (error) {
      const problema = problemaDe(error);
      if (problema.status === 404 || problema.status === 409) {
        this.avisos.add({ severity: 'warn', summary: 'Revise la cola de impresión', detail: problema.detail, key: 'global' });
      }
    } finally {
      this.resolviendo.set(false);
      this.seguir(lote.id);
      this.enfocarCedula();
    }
  }

  /** Muestra otra vez una entrega de hoy, para resolver o reimprimir sus boletas. */
  protected async verEntrega(id: number): Promise<void> {
    try {
      this.lote.set(await firstValueFrom(this.entregasApi.detalle(id)));
      this.seguir(id);
    } catch (error) {
      this.avisos.add({ severity: 'error', summary: 'No se abrió la entrega', detail: problemaDe(error).detail, key: 'global' });
    }
  }

  // ───────────── seguimiento de impresión ─────────────

  /** Consulta el estado del lote mientras haya boletas sin terminar (RF-GEN-08, polling de 04_ARQUITECTURA §8). */
  private seguir(entregaId: number): void {
    this.detenerSeguimiento();
    const consultar = async () => {
      try {
        const actual = await firstValueFrom(this.entregasApi.seguimiento(entregaId));
        if (this.lote()?.id !== entregaId) {
          return;
        }
        this.lote.set(actual);
        if (actual.boletas.every((b) => terminado(b.impresion))) {
          this.detenerSeguimiento();
          void this.cargarUltimas(actual.rifaId);
        }
      } catch {
        // Un corte breve no detiene el seguimiento: se intenta de nuevo en la siguiente vuelta.
      }
    };
    void consultar();
    this.seguimiento = setInterval(() => void consultar(), INTERVALO_SEGUIMIENTO_MS);
  }

  private detenerSeguimiento(): void {
    if (this.seguimiento !== null) {
      clearInterval(this.seguimiento);
      this.seguimiento = null;
    }
  }

  // ───────────── teclado (RF-GEN-11) ─────────────

  protected teclado(evento: KeyboardEvent): void {
    if (document.querySelector('.p-dialog-mask')) {
      return; // Un diálogo abierto maneja su propio teclado.
    }
    if (evento.key === 'F2') {
      evento.preventDefault();
      this.reiniciar();
    } else if (evento.key === 'F9') {
      evento.preventDefault();
      this.solicitarGenerar();
    } else if (evento.altKey && evento.key.toLowerCase() === 'r') {
      evento.preventDefault();
      if (this.loteFallidas().length) {
        void this.resolverFallidas('reintentar');
      } else if (this.loteImpreso()) {
        this.pedirReimprimir();
      }
    } else if (evento.key === 'Escape') {
      this.reiniciar();
    } else if (/^[1-9]$/.test(evento.key) && !this.escribiendo(evento)) {
      const premio = this.premios()?.[Number(evento.key) - 1];
      if (premio && this.paso() === 'listo') {
        evento.preventDefault();
        this.elegirPremio(premio.id);
      }
    }
  }

  private escribiendo(evento: KeyboardEvent): boolean {
    const destino = evento.target as HTMLElement | null;
    return !!destino && (destino.tagName === 'INPUT' || destino.tagName === 'TEXTAREA' || destino.isContentEditable);
  }

  // ───────────── apoyo ─────────────

  /** Vuelve a la cédula sin borrar el último lote (05_FLUJOS F1: Esc). */
  protected reiniciar(): void {
    this.paso.set('cedula');
    this.cliente.set(null);
    this.conteo.set(null);
    this.errorCedula.set(null);
    this.cedula.setValue('');
    this.cantidad.setValue('1');
    this.enfocarCedula();
  }

  private enfocarCedula(): void {
    setTimeout(() => this.campoCedula()?.nativeElement.focus());
  }

  /** Enfoca y selecciona, para que lo que se digite reemplace el 1. */
  private enfocarCantidad(): void {
    setTimeout(() => {
      this.campoCantidad()?.nativeElement.focus();
      this.campoCantidad()?.nativeElement.select();
    });
  }

  private async cargarRifa(rifaId: number): Promise<void> {
    try {
      const detalle = await firstValueFrom(this.rifasApi.detalle(rifaId));
      if (this.rifaActiva.rifa()?.id !== rifaId) {
        return;
      }
      const vigentes = detalle.premios.filter((p) => !p.retirado);
      this.premios.set(vigentes);
      this.siguienteNumero.set(detalle.ultimoNumero + 1);
      // RF-GEN-05: el único premio, o el último usado en este equipo.
      const recordado = Number(localStorage.getItem(`${CLAVE_ULTIMO_PREMIO}.${rifaId}`));
      const elegido = vigentes.find((p) => p.id === recordado) ?? (vigentes.length === 1 ? vigentes[0] : null);
      this.premioId.set(elegido?.id ?? null);
    } catch (error) {
      this.premios.set([]);
      this.avisos.add({ severity: 'error', summary: 'No se cargó la rifa', detail: problemaDe(error).detail, key: 'global' });
    }
    void this.cargarUltimas(rifaId);
  }

  private async cargarUltimas(rifaId: number): Promise<void> {
    try {
      this.ultimas.set(await firstValueFrom(this.entregasApi.deHoy(rifaId, 8)));
    } catch {
      this.ultimas.set([]);
    }
  }
}
