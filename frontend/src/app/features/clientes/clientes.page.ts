import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { LucideChevronRight, LucideSearch, LucideUpload, LucideUserPlus, LucideUsers } from '@lucide/angular';
import { MessageService } from 'primeng/api';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Paginator, PaginatorState } from 'primeng/paginator';
import { Subject, catchError, of, startWith, switchMap, tap } from 'rxjs';

import { AuthStore } from '../../core/auth/auth.store';
import { FORMATO_FECHA, ZONA_COLOMBIA } from '../../shared/formato/formato';
import { TelefonoPipe } from '../../shared/formato/telefono.pipe';
import { ClientesApi } from './clientes.api';
import { FichaCliente, FiltroClientes, PaginaClientes } from './clientes.models';
import { EsqueletoTabla } from '../../shared/esqueleto/esqueleto-tabla';
import { NuevoClienteDialogo } from './nuevo-cliente.dialogo';

const TAMANO_PAGINA = 20;

interface Consulta {
  q: string;
  filtro: FiltroClientes;
  pagina: number;
}

/** Lista de clientes con búsqueda y filtros (RF-CLI-02, mockup "Clientes"). */
@Component({
  selector: 'tq-clientes-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    TelefonoPipe,
    RouterLink,
    Button,
    InputText,
    Paginator,
    NuevoClienteDialogo,
    EsqueletoTabla,
    LucideSearch,
    LucideUserPlus,
    LucideUpload,
    LucideChevronRight,
    LucideUsers,
  ],
  templateUrl: './clientes.page.html',
  styleUrl: './clientes.page.css',
})
export class ClientesPage implements OnInit {
  private readonly api = inject(ClientesApi);
  private readonly router = inject(Router);
  private readonly avisos = inject(MessageService);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly auth = inject(AuthStore);

  protected readonly formatoFecha = FORMATO_FECHA;
  protected readonly zona = ZONA_COLOMBIA;
  protected readonly tamano = TAMANO_PAGINA;

  protected readonly texto = signal('');
  protected readonly filtro = signal<FiltroClientes>('TODOS');
  protected readonly pagina = signal(0);
  protected readonly resultado = signal<PaginaClientes | null>(null);
  protected readonly cargando = signal(true);
  protected readonly error = signal(false);
  protected readonly dialogoNuevo = signal(false);

  protected readonly filtros = computed(() => {
    const c = this.resultado()?.contadores;
    return [
      { valor: 'TODOS' as const, etiqueta: 'Todos', n: c?.total },
      { valor: 'ACTIVOS' as const, etiqueta: 'Activos', n: c?.activos },
      { valor: 'INACTIVOS' as const, etiqueta: 'Inactivos', n: c?.inactivos },
      { valor: 'SIN_AUTORIZACION' as const, etiqueta: 'Sin autorización de datos', n: c?.sinAutorizacion },
    ];
  });

  private readonly consultas = new Subject<Consulta>();

  ngOnInit(): void {
    this.consultas
      .pipe(
        startWith(this.consultaActual()),
        tap(() => this.cargando.set(true)),
        switchMap((c) =>
          this.api.buscar(c.q, c.filtro, 'NOMBRE', c.pagina, TAMANO_PAGINA).pipe(
            tap(() => this.error.set(false)),
            catchError(() => {
              this.error.set(true);
              return of(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((pagina) => {
        this.cargando.set(false);
        if (pagina) {
          this.resultado.set(pagina);
        }
      });
  }

  /** Búsqueda mientras se escribe: espera a que el usuario haga una pausa corta. */
  private busquedaPendiente: ReturnType<typeof setTimeout> | undefined;

  protected escribir(valor: string): void {
    this.texto.set(valor);
    clearTimeout(this.busquedaPendiente);
    this.busquedaPendiente = setTimeout(() => {
      this.pagina.set(0);
      this.consultar();
    }, 250);
  }

  protected elegirFiltro(filtro: FiltroClientes): void {
    this.filtro.set(filtro);
    this.pagina.set(0);
    this.consultar();
  }

  protected cambiarPagina(evento: PaginatorState): void {
    this.pagina.set(evento.page ?? 0);
    this.consultar();
  }

  protected abrir(id: number): void {
    void this.router.navigate(['/clientes', id]);
  }

  protected registrado(ficha: FichaCliente): void {
    this.avisos.add({
      severity: 'success',
      summary: 'Cliente registrado',
      detail: `${ficha.nombres} ${ficha.apellidos}`,
      key: 'global',
    });
    void this.router.navigate(['/clientes', ficha.id]);
  }

  protected consultar(): void {
    this.consultas.next(this.consultaActual());
  }

  private consultaActual(): Consulta {
    return { q: this.texto().trim(), filtro: this.filtro(), pagina: this.pagina() };
  }
}
