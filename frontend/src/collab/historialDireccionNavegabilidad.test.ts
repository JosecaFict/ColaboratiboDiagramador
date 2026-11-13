import { describe, expect, it } from 'vitest'
import { estadoVacio, type EstadoModelo } from '../canvas/applyOperation'
import type { AppliedOperation, CommandType, UmlClass, UmlRelationship } from '../contracts/command'
import { describir, indiceDeNombres } from '../historial/describir'
import { entradaDe } from './historialLocal'

/** Deshacer local e historial de las rebanadas d, e y f (ADR-014, 2026-11-13). */

const clase = (): UmlClass => ({
  id: 'c', diagramId: 'd', name: 'Servicio', isAbstract: false, weak: false, erKind: 'STRONG',
  inheritanceStrategy: 'JOINED', externalId: 'EAID_C',
  attributes: [{
    id: 'a', classId: 'c', name: 'n', dataType: 'int', visibility: 'PRIVATE', pk: false, required: false,
    unique: false, ordinal: 0, multivalued: false, derived: false, partialKey: false, externalId: 'EAID_A',
  }],
  methods: [{
    id: 'm', classId: 'c', name: 'leer', returnType: 'void', visibility: 'PUBLIC', ordinal: 0, externalId: 'EAID_M',
    params: [{ name: 'x', type: 'int' }, { name: 'y', type: 'int', direction: 'out' }],
  }],
})
const relacion = (extra: Partial<UmlRelationship> = {}): UmlRelationship => ({
  id: 'r', diagramId: 'd', sourceClassId: 'c', targetClassId: 'c', kind: 'ASSOCIATION', identifying: false,
  degree: 2, ...extra,
})
const estado = (r: UmlRelationship = relacion()): EstadoModelo => ({
  ...estadoVacio('d'), classes: [clase()], relationships: [r],
  layout: { c: { elementId: 'c', x: 0, y: 0, width: 170, height: 60 } },
})

describe('deshacer: navegabilidad (e)', () => {
  it('UPDATE_RELATION de la navegabilidad: antes ausente = null, y el inverso vuelve a null', () => {
    const e = entradaDe(estado(), 'UPDATE_RELATION', { relationId: 'r', sourceNavigable: false })!
    expect(e.hacer.payload).toMatchObject({ sourceNavigable: false, esperado: { sourceNavigable: null } })
    expect(e.deshacer.payload).toMatchObject({ sourceNavigable: null, esperado: { sourceNavigable: false } })
  })

  it('volver a "sin especificar" se deshace al valor que tenia', () => {
    const e = entradaDe(estado(relacion({ targetNavigable: true })), 'UPDATE_RELATION',
      { relationId: 'r', targetNavigable: null })!
    expect(e.deshacer.payload).toMatchObject({ targetNavigable: true, esperado: { targetNavigable: null } })
  })

  it('no cambiar nada no deja entrada', () => {
    expect(entradaDe(estado(), 'UPDATE_RELATION', { relationId: 'r', sourceNavigable: null })).toBeNull()
  })

  it('pasar a generalizacion limpiando la navegabilidad se deshace de un solo comando', () => {
    const e = entradaDe(estado(relacion({ sourceNavigable: false })), 'UPDATE_RELATION',
      { relationId: 'r', kind: 'GENERALIZATION', sourceNavigable: null, targetNavigable: null })!
    expect(e.deshacer.payload).toMatchObject({ kind: 'ASSOCIATION', sourceNavigable: false, targetNavigable: null })
  })

  it('borrar una relacion y deshacer la recrea con navegabilidad e id externo', () => {
    const e = entradaDe(estado(relacion({ sourceNavigable: false, targetNavigable: true, externalId: 'EAID_R' })),
      'DELETE_RELATION', { relationId: 'r' })!
    expect(e.hacer.payload).toMatchObject({ esperado: { sourceNavigable: false, targetNavigable: true, externalId: 'EAID_R' } })
    expect(e.deshacer).toMatchObject({ type: 'CREATE_RELATION', payload: {
      sourceNavigable: false, targetNavigable: true, externalId: 'EAID_R',
    } })
  })

  it('una relacion sin navegabilidad se recrea sin esas claves', () => {
    const e = entradaDe(estado(), 'DELETE_RELATION', { relationId: 'r' })!
    expect(e.deshacer.payload).not.toHaveProperty('sourceNavigable')
    expect(e.deshacer.payload).not.toHaveProperty('externalId')
  })
})

describe('deshacer: direccion de los parametros (d)', () => {
  it('UPDATE_METHOD con params: antes y despues llevan direction siempre (ausente = in)', () => {
    const nuevos = [{ name: 'x', type: 'int', direction: 'inout' }, { name: 'y', type: 'int', direction: 'out' }]
    const e = entradaDe(estado(), 'UPDATE_METHOD', { methodId: 'm', params: nuevos })!
    expect(e.hacer.payload).toMatchObject({ params: nuevos, esperado: { params: [
      { name: 'x', type: 'int', direction: 'in' }, { name: 'y', type: 'int', direction: 'out' }] } })
    expect(e.deshacer.payload).toMatchObject({ params: [
      { name: 'x', type: 'int', direction: 'in' }, { name: 'y', type: 'int', direction: 'out' }],
    esperado: { params: nuevos } })
  })

  it('poner la misma direccion que ya tenia (in explicito sobre ausente) no deja entrada', () => {
    const mismos = [{ name: 'x', type: 'int', direction: 'in' }, { name: 'y', type: 'int', direction: 'out' }]
    expect(entradaDe(estado(), 'UPDATE_METHOD', { methodId: 'm', params: mismos })).toBeNull()
  })

  it('quitar un metodo y deshacer lo vuelve a crear con la direccion de sus parametros y su id externo', () => {
    const e = entradaDe(estado(), 'REMOVE_METHOD', { methodId: 'm' })!
    expect(e.deshacer).toMatchObject({ type: 'ADD_METHOD', payload: { externalId: 'EAID_M', params: [
      { name: 'x', type: 'int' }, { name: 'y', type: 'int', direction: 'out' }] } })
  })
})

describe('deshacer: identificador externo (f)', () => {
  it('quitar un atributo y deshacer lo recrea con su id externo', () => {
    const e = entradaDe(estado(), 'REMOVE_ATTRIBUTE', { attributeId: 'a' })!
    expect(e.deshacer.payload).toMatchObject({ externalId: 'EAID_A' })
  })

  it('borrar una clase y deshacer la recrea con el id externo de la clase y de sus miembros', () => {
    const e = entradaDe(estado(), 'DELETE_CLASS', { classId: 'c' })!
    const pasos = e.deshacer.payload.comandos as { type: CommandType; payload: Record<string, unknown> }[]
    expect(pasos.find((p) => p.type === 'CREATE_CLASS')!.payload).toMatchObject({ externalId: 'EAID_C' })
    expect(pasos.find((p) => p.type === 'ADD_ATTRIBUTE')!.payload).toMatchObject({ externalId: 'EAID_A' })
    expect(pasos.find((p) => p.type === 'ADD_METHOD')!.payload).toMatchObject({ externalId: 'EAID_M' })
  })

  it('agregar un atributo con id externo: el inverso lo espera igual (REMOVE_ATTRIBUTE)', () => {
    const e = entradaDe(estado(), 'ADD_ATTRIBUTE',
      { attributeId: 'a2', classId: 'c', name: 'z', dataType: 'int', externalId: 'EAID_Z' })!
    expect(e.deshacer.payload).toMatchObject({ esperado: { externalId: 'EAID_Z' } })
  })
})

describe('historial en palabras', () => {
  let seq = 0
  const op = (type: CommandType, payload: Record<string, unknown>): AppliedOperation => ({
    opId: `op-${++seq}`, seq, type, origin: 'MOUSE', payload, userId: 'ana', ts: '2026-11-13T10:00:00Z',
  })
  const ops = [
    op('CREATE_CLASS', { classId: 'c', name: 'Servicio', x: 0, y: 0 }),
    op('ADD_METHOD', { methodId: 'm', classId: 'c', name: 'leer' }),
    op('CREATE_RELATION', { relationId: 'r', sourceClassId: 'c', targetClassId: 'c', kind: 'ASSOCIATION' }),
  ]
  const modelo = ops.reduce((acc, o) => ({ ...acc }), estadoVacio('d'))
  const indice = indiceDeNombres(modelo, ops)

  it('cambiar la navegabilidad de una relacion se lee como tal', () => {
    expect(describir(op('UPDATE_RELATION', { relationId: 'r', sourceNavigable: false }), indice))
      .toContain('cambió la navegabilidad de la relación')
    // Dos extremos a la vez: la misma frase, sin repetirse.
    expect(describir(op('UPDATE_RELATION', { relationId: 'r', sourceNavigable: true, targetNavigable: null }), indice))
      .toMatch(/cambió la navegabilidad de /)
  })

  it('cambiar los parametros (incluida su direccion) se lee como tal', () => {
    expect(describir(op('UPDATE_METHOD', { methodId: 'm', params: [{ name: 'x', type: 'int', direction: 'out' }] }), indice))
      .toBe('cambió los parámetros del método «leer()»')
  })
})
