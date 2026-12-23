import { definePreset } from '@primeuix/themes';
import Aura from '@primeuix/themes/aura';

/**
 * Tema de Tiqueo sobre Aura: azul noche y un solo color de acción (06_MOCKUPS, D-35).
 * La apariencia de los controles se define solo aquí, con tokens (00_ANALISIS §9, regla 2).
 */
export const TiqueoPreset = definePreset(Aura, {
  primitive: {
    borderRadius: { none: '0', xs: '4px', sm: '6px', md: '8px', lg: '10px', xl: '14px' },
    // Más oscuros que en Aura: como texto (avisos y botones sin fondo) deben cumplir el contraste AA (RNF-05).
    red: { 500: '#c9362c', 600: '#c0352b' },
    green: { 600: '#127a46' },
    yellow: { 600: '#a15c07' },
    orange: { 600: '#a15c07' },
  },
  semantic: {
    primary: {
      50: '#eef3fe',
      100: '#dce7fd',
      200: '#bacffb',
      300: '#8eb0f7',
      400: '#5a8df3',
      500: '#2a67df',
      600: '#2459c8',
      700: '#1e48a2',
      800: '#1b3c82',
      900: '#1a3468',
      950: '#11213f',
    },
    colorScheme: {
      light: {
        surface: {
          0: '#ffffff',
          50: '#f4f6fa',
          100: '#eef1f6',
          200: '#e3e8f0',
          300: '#d3dbe7',
          400: '#a7b2c5',
          500: '#5f6b83',
          600: '#4a5873',
          700: '#33425e',
          800: '#1f2d48',
          900: '#0f1b33',
          950: '#0b1428',
        },
      },
    },
  },
});
