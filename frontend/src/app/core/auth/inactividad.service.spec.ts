import { DestroyRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { InactividadService, MINUTOS_INACTIVIDAD } from './inactividad.service';

describe('InactividadService', () => {
  let servicio: InactividadService;
  const alDestruir: (() => void)[] = [];
  const destroyRef = { onDestroy: (fn: () => void) => alDestruir.push(fn) } as unknown as DestroyRef;

  beforeEach(() => {
    vi.useFakeTimers();
    sessionStorage.clear();
    TestBed.configureTestingModule({});
    servicio = TestBed.inject(InactividadService);
    servicio.vigilar(destroyRef);
  });

  afterEach(() => {
    alDestruir.splice(0).forEach((fn) => fn());
    vi.useRealTimers();
  });

  it('bloquea la pantalla a los 15 minutos sin actividad', () => {
    vi.advanceTimersByTime(MINUTOS_INACTIVIDAD * 60_000 - 1);
    expect(servicio.bloqueada()).toBe(false);
    vi.advanceTimersByTime(1);
    expect(servicio.bloqueada()).toBe(true);
    expect(sessionStorage.getItem('tiqueo.pantalla-bloqueada')).toBe('1');
  });

  it('la actividad reinicia la cuenta', () => {
    vi.advanceTimersByTime(14 * 60_000);
    document.dispatchEvent(new KeyboardEvent('keydown'));
    vi.advanceTimersByTime(14 * 60_000);
    expect(servicio.bloqueada()).toBe(false);
  });

  it('al desbloquear vuelve a contar desde cero', () => {
    servicio.bloquear();
    servicio.desbloquear();
    expect(servicio.bloqueada()).toBe(false);
    expect(sessionStorage.getItem('tiqueo.pantalla-bloqueada')).toBeNull();
    vi.advanceTimersByTime(MINUTOS_INACTIVIDAD * 60_000);
    expect(servicio.bloqueada()).toBe(true);
  });
});
