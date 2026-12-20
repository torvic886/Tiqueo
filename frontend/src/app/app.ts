import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { Toast } from 'primeng/toast';

/** Raíz: rutas y avisos globales (toast). */
@Component({
  selector: 'tq-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, Toast],
  template: `
    <router-outlet />
    <p-toast key="global" position="top-right" />
  `,
})
export class App {}
