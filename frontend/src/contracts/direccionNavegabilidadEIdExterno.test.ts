import { describe, expect, it } from 'vitest'
import { direccionDe } from './command'
import type { UmlClass, UmlMethod, UmlParametro, UmlRelationship } from './command'

/**
 * Contrato UML 2.5.1 v1, rebanadas (d), (e) y (f) (D-15): direction del parametro, navegabilidad de la
 * relacion e identificador externo. Aqui solo viven los TIPOS: aplicar la operacion en el cliente es de
 * Pedro (applyOperation.ts, historialLocal.ts).
 */
describe('direction del parametro', () => {
  it('ausente vale in: un parametro de un snapshot anterior a V15 sigue siendo un UmlParametro', () => {
    const anterior: UmlParametro = { name: 'isbn', type: 'string' }
    expect(direccionDe(anterior)).toBe('in')
  })

  it('out e inout se conservan', () => {
    expect(direccionDe({ name: 'r', type: 'Libro', direction: 'out' })).toBe('out')
    expect(direccionDe({ name: 'r', type: 'Libro', direction: 'inout' })).toBe('inout')
  })

  it('return no es una direccion del contrato', () => {
    // @ts-expect-error `return` no existe: el retorno va en returnType
    const invalido: UmlParametro = { name: 'r', type: 'Libro', direction: 'return' }
    expect(invalido).toBeDefined()
  })
})

describe('navegabilidad de la relacion', () => {
  const base: UmlRelationship = {
    id: 'r', diagramId: 'd', sourceClassId: 'a', targetClassId: 'b', kind: 'ASSOCIATION',
    identifying: false, degree: 2,
  }

  it('ausente y null son lo mismo: sin especificar', () => {
    const conNull: UmlRelationship = { ...base, sourceNavigable: null, targetNavigable: null }
    expect(base.sourceNavigable ?? null).toBeNull()
    expect(conNull.targetNavigable ?? null).toBeNull()
  })

  it('true y false son valores distintos de sin especificar', () => {
    const r: UmlRelationship = { ...base, sourceNavigable: false, targetNavigable: true }
    expect(r.sourceNavigable ?? null).toBe(false)
    expect(r.targetNavigable ?? null).toBe(true)
  })
})

describe('identificador externo', () => {
  it('es opcional en las cuatro entidades', () => {
    const clase: UmlClass = {
      id: 'c', diagramId: 'd', name: 'Libro', isAbstract: false, weak: false, erKind: 'STRONG',
      inheritanceStrategy: 'JOINED', attributes: [], methods: [], externalId: 'EAID_1',
    }
    const metodo: UmlMethod = {
      id: 'm', classId: 'c', name: 'buscar', returnType: 'void', params: [], visibility: 'PUBLIC',
      ordinal: 0, externalId: null,
    }
    expect(clase.externalId).toBe('EAID_1')
    expect(metodo.externalId ?? null).toBeNull()
  })

  it.todo('ADD_METHOD, CREATE_RELATION y UPDATE_RELATION aplicados en el cliente conservan direction, navegabilidad y externalId (Pedro: applyOperation.ts)')
  it.todo('deshacer REMOVE_METHOD y DELETE_RELATION en el cliente conserva direction, navegabilidad y externalId (Pedro: historialLocal)')
})
