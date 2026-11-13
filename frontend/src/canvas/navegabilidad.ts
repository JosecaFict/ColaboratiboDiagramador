import type { RelationKind } from '../contracts/command'

// ============================================================================
// NAVEGABILIDAD (UML 2.5.1, 11.5.4; ADR-014, rebanada e)
//
// true  -> flecha abierta en ese extremo; false -> una "x" cerca del extremo;
// null/ausente -> sin marca (sin especificar). Generalizacion y realizacion no
// tienen navegabilidad (regla V7): jamas se dibuja nada aca.
// ============================================================================

export const SIN_NAVEGABILIDAD: ReadonlySet<RelationKind> = new Set(['GENERALIZATION', 'REALIZATION'])

export interface MarcasDeNavegabilidad {
  /** Marcador a usar en el extremo ORIGEN (reemplaza `fallback` si hay flecha navegable). */
  inicio: string | undefined
  /** Marcador a usar en el extremo DESTINO. */
  fin: string | undefined
  /** Extremos que llevan la "x" (no navegable). */
  cruces: { origen: boolean; destino: boolean }
}

export const FLECHA_NAVEGABLE_INICIO = 'url(#flecha-navegable-inicio)'
export const FLECHA_NAVEGABLE_FIN = 'url(#flecha-abierta)'

/**
 * Combina los marcadores propios del tipo (rombo, triangulo...) con los de la
 * navegabilidad. El marcador del tipo manda: el rombo del extremo "todo" no se
 * reemplaza por una flecha.
 */
export function marcasDeNavegabilidad(
  r: { kind: RelationKind; sourceNavigable?: boolean | null; targetNavigable?: boolean | null },
  propios: { inicio: string | undefined; fin: string | undefined },
): MarcasDeNavegabilidad {
  if (SIN_NAVEGABILIDAD.has(r.kind)) {
    return { ...propios, cruces: { origen: false, destino: false } }
  }
  return {
    inicio: propios.inicio ?? (r.sourceNavigable === true ? FLECHA_NAVEGABLE_INICIO : undefined),
    fin: propios.fin ?? (r.targetNavigable === true ? FLECHA_NAVEGABLE_FIN : undefined),
    cruces: { origen: r.sourceNavigable === false, destino: r.targetNavigable === false },
  }
}

/** Los dos trazos de la "x", a `separacion` px del extremo, siguiendo el tramo hacia `hacia`. */
export function trazosDeCruz(
  extremo: { x: number; y: number }, hacia: { x: number; y: number }, separacion = 16, lado = 5,
): [number, number, number, number][] {
  const dx = hacia.x - extremo.x
  const dy = hacia.y - extremo.y
  const largo = Math.hypot(dx, dy) || 1
  const cx = extremo.x + (dx / largo) * separacion
  const cy = extremo.y + (dy / largo) * separacion
  return [
    [cx - lado, cy - lado, cx + lado, cy + lado],
    [cx - lado, cy + lado, cx + lado, cy - lado],
  ]
}
