import { renderToStaticMarkup } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import type { ElementLayout, RelationKind, UmlClass, UmlRelationship } from '../contracts/command'
import { direccionDe } from '../contracts/command'
import { PanelPropiedades } from '../panel/PanelPropiedades'
import { PanelRelacion } from '../panel/PanelRelacion'
import { Canvas } from './Canvas'
import { aplicarOperacion, estadoVacio } from './applyOperation'
import { marcasDeNavegabilidad, trazosDeCruz } from './navegabilidad'

/** Rebanadas d, e y f del contrato v1 (ADR-014, 2026-11-13): direccion, navegabilidad e identificador externo. */

const clase = (id: string, extra: Partial<UmlClass> = {}): UmlClass => ({
  id, diagramId: 'd', name: id, isAbstract: false, weak: false, erKind: 'STRONG', inheritanceStrategy: 'JOINED',
  attributes: [], methods: [], ...extra,
})
const rel = (kind: RelationKind, extra: Partial<UmlRelationship> = {}): UmlRelationship => ({
  id: 'r', diagramId: 'd', sourceClassId: 'a', targetClassId: 'b', kind, identifying: false, degree: 2, ...extra,
})
const layout: Record<string, ElementLayout> = {
  a: { elementId: 'a', x: 10, y: 10, width: 120, height: 60 },
  b: { elementId: 'b', x: 300, y: 10, width: 120, height: 60 },
}
const dibujar = (r: UmlRelationship, clases = [clase('a'), clase('b')]) =>
  renderToStaticMarkup(<Canvas view="CLASS" classes={clases} relationships={[r]} layout={layout} locks={{}} />)

describe('direccionDe', () => {
  it('ausente o desconocida es in; out e inout se respetan sin importar mayusculas', () => {
    expect(direccionDe({})).toBe('in')
    expect(direccionDe({ direction: null })).toBe('in')
    expect(direccionDe({ direction: 'OUT' })).toBe('out')
    expect(direccionDe({ direction: 'inout' })).toBe('inout')
    expect(direccionDe({ direction: 'return' })).toBe('in')
  })
})

describe('marcasDeNavegabilidad', () => {
  const propios = { inicio: undefined, fin: undefined }
  it('true pone flecha en ese extremo; false pone la cruz; null no pone nada', () => {
    const m = marcasDeNavegabilidad({ kind: 'ASSOCIATION', sourceNavigable: false, targetNavigable: true }, propios)
    expect(m.fin).toBe('url(#flecha-abierta)')
    expect(m.inicio).toBeUndefined()
    expect(m.cruces).toEqual({ origen: true, destino: false })
    const nada = marcasDeNavegabilidad({ kind: 'ASSOCIATION', sourceNavigable: null }, propios)
    expect(nada).toEqual({ inicio: undefined, fin: undefined, cruces: { origen: false, destino: false } })
  })
  it('el origen navegable usa la flecha girada', () => {
    expect(marcasDeNavegabilidad({ kind: 'ASSOCIATION', sourceNavigable: true }, propios).inicio)
      .toBe('url(#flecha-navegable-inicio)')
  })
  it('el marcador propio del tipo (rombo) no se reemplaza', () => {
    const m = marcasDeNavegabilidad({ kind: 'COMPOSITION', sourceNavigable: true, targetNavigable: false },
      { inicio: 'url(#rombo-relleno)', fin: undefined })
    expect(m.inicio).toBe('url(#rombo-relleno)')
    expect(m.cruces.destino).toBe(true)
  })
  it('generalizacion y realizacion no dibujan nada, aunque traigan datos (V7)', () => {
    for (const kind of ['GENERALIZATION', 'REALIZATION'] as const) {
      const m = marcasDeNavegabilidad({ kind, sourceNavigable: false, targetNavigable: true },
        { inicio: undefined, fin: 'url(#triangulo-hueco)' })
      expect(m).toEqual({ inicio: undefined, fin: 'url(#triangulo-hueco)', cruces: { origen: false, destino: false } })
    }
  })
  it('la cruz queda a 16 px del extremo, sobre la linea', () => {
    const [t1] = trazosDeCruz({ x: 0, y: 0 }, { x: 100, y: 0 })
    expect(t1).toEqual([11, -5, 21, 5])
  })
})

describe('Canvas: navegabilidad y direccion', () => {
  it('sin navegabilidad no hay flecha ni cruz (como antes)', () => {
    const html = dibujar(rel('ASSOCIATION'))
    expect(html).not.toContain('class="cruz-no-navegable"')
    expect(html).not.toMatch(/<polyline[^>]*marker-(start|end)/)
  })
  it('navegable al destino dibuja la flecha; no navegable al origen dibuja una cruz (dos trazos)', () => {
    const html = dibujar(rel('ASSOCIATION', { targetNavigable: true, sourceNavigable: false }))
    expect(html).toMatch(/<polyline[^>]*marker-end="url\(#flecha-abierta\)"/)
    expect(html.match(/class="cruz-no-navegable"/g)?.length).toBe(2)
  })
  it('una generalizacion con navegabilidad (dato inconsistente) no dibuja la cruz', () => {
    expect(dibujar(rel('GENERALIZATION', { sourceNavigable: false }))).not.toContain('class="cruz-no-navegable"')
  })
  it('la firma del metodo antepone out/inout y omite in', () => {
    const c = clase('a', { methods: [{
      id: 'm', classId: 'a', name: 'leer', returnType: 'void', visibility: 'PUBLIC', ordinal: 0,
      params: [{ name: 'x', type: 'int' }, { name: 'y', type: 'int', direction: 'in' },
               { name: 'z', type: 'int', direction: 'out' }, { name: 'w', type: 'int', direction: 'inout' }],
    }] })
    const html = renderToStaticMarkup(
      <Canvas view="CLASS" classes={[c]} relationships={[]} layout={layout} locks={{}} />)
    expect(html).toContain('leer(x: int, y: int, out z: int, inout w: int)')
  })
})

describe('aplicarOperacion: campos nuevos', () => {
  const op = (type: string, payload: Record<string, unknown>) =>
    ({ opId: 'o', seq: 1, type, origin: 'MOUSE', userId: 'u', ts: '', payload }) as never

  it('CREATE_RELATION conserva navegabilidad (incluido false) y externalId; sin ellos no hay claves', () => {
    const e0 = { ...estadoVacio('d'), classes: [clase('a'), clase('b')] }
    const con = aplicarOperacion(e0, op('CREATE_RELATION', {
      relationId: 'r', sourceClassId: 'a', targetClassId: 'b', kind: 'ASSOCIATION',
      sourceNavigable: false, targetNavigable: true, externalId: 'EAID_1',
    })).relationships[0]
    expect(con).toMatchObject({ sourceNavigable: false, targetNavigable: true, externalId: 'EAID_1' })
    const sin = aplicarOperacion(e0, op('CREATE_RELATION', {
      relationId: 'r', sourceClassId: 'a', targetClassId: 'b', kind: 'ASSOCIATION',
    })).relationships[0]
    expect(sin).not.toHaveProperty('sourceNavigable')
    expect(sin).not.toHaveProperty('externalId')
  })

  it('UPDATE_RELATION cambia la navegabilidad y null la vuelve a "sin especificar"', () => {
    let e = { ...estadoVacio('d'), classes: [clase('a'), clase('b')], relationships: [rel('ASSOCIATION')] }
    e = aplicarOperacion(e, op('UPDATE_RELATION', { relationId: 'r', sourceNavigable: false, esperado: { sourceNavigable: null } }))
    expect(e.relationships[0].sourceNavigable).toBe(false)
    e = aplicarOperacion(e, op('UPDATE_RELATION', { relationId: 'r', sourceNavigable: null }))
    expect(e.relationships[0].sourceNavigable).toBeNull()
  })

  it('UPDATE_METHOD reemplaza params con su direccion', () => {
    let e = aplicarOperacion(estadoVacio('d'), op('CREATE_CLASS', { classId: 'c', name: 'X', x: 0, y: 0 }))
    e = aplicarOperacion(e, op('ADD_METHOD', { methodId: 'm', classId: 'c', name: 'f', params: [{ name: 'p', type: 'int' }], externalId: 'M1' }))
    e = aplicarOperacion(e, op('UPDATE_METHOD', { methodId: 'm', params: [{ name: 'p', type: 'int', direction: 'inout' }] }))
    expect(e.classes[0].methods[0].params[0].direction).toBe('inout')
    expect(e.classes[0].methods[0].externalId).toBe('M1')
  })

  it('externalId entra al crear clase y atributo', () => {
    let e = aplicarOperacion(estadoVacio('d'), op('CREATE_CLASS', { classId: 'c', name: 'X', x: 0, y: 0, externalId: 'C1' }))
    e = aplicarOperacion(e, op('ADD_ATTRIBUTE', { attributeId: 'a', classId: 'c', name: 'n', externalId: 'A1' }))
    expect(e.classes[0].externalId).toBe('C1')
    expect(e.classes[0].attributes[0].externalId).toBe('A1')
  })
})

describe('paneles: direccion, navegabilidad e id externo', () => {
  const propsClase = (c: UmlClass) => ({
    clase: c, enumeraciones: [], embebibles: [], esRaizDeJerarquia: false, onCambiarEstrategia: () => {},
    bloqueadaPorOtro: null, onRenombrar: () => {}, onAgregarAtributo: () => {},
    sugerirAtributo: async () => null, onRelacionarCon: () => {}, onActualizarAtributo: () => {},
    onQuitarAtributo: () => {}, onAgregarMetodo: () => {}, onQuitarMetodo: () => {},
    onActualizarMetodo: () => {}, onBorrarClase: () => {}, onCerrar: () => {},
  })
  const conMetodo = clase('a', { externalId: 'EAID_CLASE', methods: [{
    id: 'm', classId: 'a', name: 'f', returnType: 'void', visibility: 'PUBLIC', ordinal: 0,
    params: [{ name: 'x', type: 'int', direction: 'out' }],
  }] })

  it('cada parametro tiene su selector con la direccion vigente, y el id externo se ve como texto', () => {
    const html = renderToStaticMarkup(<PanelPropiedades {...propsClase(conMetodo)} />)
    expect(html).toContain('aria-label="Dirección de x"')
    expect(html).toMatch(/<option value="out" selected/)
    expect(html).toContain('EAID_CLASE')
    expect(html).not.toMatch(/<input[^>]*EAID_CLASE/)   // solo lectura: no es un campo editable
  })

  it('sin id externo no se dibuja la linea', () => {
    expect(renderToStaticMarkup(<PanelPropiedades {...propsClase(clase('a'))} />)).not.toContain('Id externo')
  })

  const panelRel = (r: UmlRelationship) => renderToStaticMarkup(
    <PanelRelacion relacion={r} origen={clase('a')} destino={clase('b')} soloLectura={false}
                   bloqueadaPorOtro={null} onActualizar={() => {}} onBorrar={() => {}}
                   onReificar={() => null} onCerrar={() => {}} />)

  it('la navegabilidad se elige en asociacion, agregacion, composicion y dependencia', () => {
    for (const k of ['ASSOCIATION', 'AGGREGATION', 'COMPOSITION', 'DEPENDENCY'] as const) {
      expect(panelRel(rel(k))).toContain('Navegabilidad')
    }
  })
  it('se oculta en generalizacion y realizacion (V7)', () => {
    for (const k of ['GENERALIZATION', 'REALIZATION'] as const) {
      expect(panelRel(rel(k))).not.toContain('Navegabilidad')
    }
  })
  it('muestra el valor vigente de cada extremo y el id externo de la relacion', () => {
    const html = panelRel(rel('ASSOCIATION', { sourceNavigable: false, targetNavigable: true, externalId: 'EAID_REL' }))
    expect(html).toMatch(/<option value="no" selected/)
    expect(html).toMatch(/<option value="si" selected/)
    expect(html).toContain('EAID_REL')
  })
})
