import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { RifaActivaStore } from './rifa-activa.store';
import { RifasApi } from './rifas.api';
import { ResumenRifa } from './rifas.models';

function rifa(id: number): ResumenRifa {
  return { id, nombre: `Rifa ${id}`, fechaSorteo: '2027-01-30', autorizacion: null, estado: 'ACTIVA', premios: 1, ultimoNumero: 0 };
}

describe('RifaActivaStore', () => {
  let activas: ResumenRifa[];

  beforeEach(() => {
    localStorage.clear();
    activas = [];
    TestBed.configureTestingModule({
      providers: [{ provide: RifasApi, useValue: { listar: () => of(activas) } }],
    });
  });

  it('elige sola la única rifa activa y la conserva cuando se activa otra', async () => {
    const store = TestBed.inject(RifaActivaStore);
    activas = [rifa(1)];
    await store.recargar();
    expect(store.rifa()?.id).toBe(1);

    activas = [rifa(1), rifa(2)];
    await store.recargar();
    expect(store.rifa()?.id).toBe(1);
  });

  it('recuerda la rifa elegida y la olvida si deja de estar activa', async () => {
    const store = TestBed.inject(RifaActivaStore);
    activas = [rifa(1), rifa(2)];
    await store.recargar();
    expect(store.rifa()).toBeNull();

    store.elegir(2);
    expect(store.rifa()?.id).toBe(2);
    expect(localStorage.getItem('tiqueo.rifa-activa')).toBe('2');

    activas = [rifa(1), rifa(3)];
    await store.recargar();
    expect(store.rifa()).toBeNull();
  });
});
