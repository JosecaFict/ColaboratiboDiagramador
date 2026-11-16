import { describe, expect, it } from 'vitest'
import { aplicarOperacion, estadoVacio, type EstadoModelo } from '../canvas/applyOperation'
import type { AppliedOperation, UmlClass } from '../contracts/command'
import type { SugerenciaAtributo } from '../panel/PanelPropiedades'
import { planDeImportacion, revisionDe, type PropuestaDeImportacion } from './propuesta'

let n = 0
const nuevoId = () => `id-${++n}`

const sug = (rol: SugerenciaAtributo['rol'], extra: Partial<SugerenciaAtributo> = {}): SugerenciaAtributo => ({
  rol, dataType: 'string', claseRelacionada: null, claseRelacionadaId: null, confianza: 'ALTA', motivo: '', ...extra,
})

const atributo = (nombre: string, tipo: string, rol: SugerenciaAtributo['rol'] = 'ATRIBUTO',
                  extra: Partial<SugerenciaAtributo> = {}) => ({
  nombre, tipoLeido: null, tipo, pk: false, requerido: false, unico: false, multivaluado: false,
  derivado: false, claveParcial: false, yaExiste: false, sugerencia: sug(rol, extra),
})

/** Cliente y Pedido, con una relacion 1 -> 0..* y un Pedido.cliente_id que es FK. */
const propuesta = (): PropuestaDeImportacion => ({
  formato: 'JSON', fuente: 'm.json', advertencias: [],
  clases: [
    { clave: 'c', id: 'nuevo-cliente', nombre: 'Cliente', estereotipo: null, abstracta: false, idExistente: null,
      atributos: [atributo('nombre', 'string')], metodos: [] },
    { clave: 'p', id: 'nuevo-pedido', nombre: 'Pedido', estereotipo: null, abstracta: false, idExistente: null,
      atributos: [
        atributo('fecha', 'date'),
        atributo('cliente_id', 'uuid', 'RELACION', { claseRelacionada: 'Cliente', claseRelacionadaId: 'nuevo-cliente' }),
        atributo('id', 'uuid', 'IDENTIDAD'),
      ], metodos: [] },
  ],
  relaciones: [],
})

const conClase = (nombre: string, atributos: string[] = []): EstadoModelo => {
  const c: UmlClass = {
    id: 'existente-' + nombre, diagramId: 'd', name: nombre, isAbstract: false, weak: false, erKind: 'STRONG',
    inheritanceStrategy: 'JOINED', methods: [],
    attributes: atributos.map((a, i) => ({
      id: 'a' + i, classId: 'existente-' + nombre, name: a, dataType: 'string',
      visibility: 'PRIVATE', pk: false, required: false,
      unique: false, ordinal: i, multivalued: false, derived: false, partialKey: false,
    })),
  }
  return { diagramId: 'd', classes: [c], relationships: [],
    layout: { [c.id]: { elementId: c.id, x: 100, y: 300, width: 170, height: 80 } } }
}

describe('revisionDe: los valores por defecto son sugerencias', () => {
  it('la identidad arranca destildada y la FK se propone como relacion', () => {
    const r = revisionDe(propuesta())
    const [fecha, fk, id] = r.clases[1].atributos
    expect(fecha.incluir).toBe(true)
    expect(fk.comoRelacion).toBe(true)
    expect(id.incluir).toBe(false)
  })
})

describe('planDeImportacion', () => {
  it('crea las clases, sus atributos y convierte la FK en relacion', () => {
    const plan = planDeImportacion(revisionDe(propuesta()), estadoVacio('d'), nuevoId)

    expect(plan.conteo).toEqual({ clases: 2, atributos: 2, relaciones: 1, metodos: 0 })
    const relacion = plan.comandos.find((c) => c.type === 'CREATE_RELATION')!
    // Muchos pedidos, un cliente: la FK queda del lado de Pedido.
    expect(relacion.payload).toMatchObject({
      sourceClassId: 'nuevo-pedido', targetClassId: 'nuevo-cliente', sourceMultiplicity: '0..*', targetMultiplicity: '1',
    })
    expect(plan.comandos.some((c) => c.type === 'ADD_ATTRIBUTE' && c.payload.name === 'cliente_id')).toBe(false)
  })

  it('la visibilidad y el valor por defecto del archivo viajan en ADD_ATTRIBUTE, solo si vinieron (T-05)', () => {
    const p = propuesta()
    p.clases[0].atributos.push({ ...atributo('estado', 'string'), visibilidad: 'PROTECTED', valorPorDefecto: 'ACTIVO' })
    const comandos = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId).comandos
      .filter((c) => c.type === 'ADD_ATTRIBUTE')
    const estado = comandos.find((c) => c.payload.name === 'estado')!
    expect(estado.payload).toMatchObject({ visibility: 'PROTECTED', defaultValue: 'ACTIVO' })
    // Sin datos del archivo, ni la clave va: el backend pone PRIVATE y sin valor inicial.
    const nombre = comandos.find((c) => c.payload.name === 'nombre')!
    expect(nombre.payload).not.toHaveProperty('visibility')
    expect(nombre.payload).not.toHaveProperty('defaultValue')
  })

  it('las marcas de atributo (estatico, solo lectura) viajan en ADD_ATTRIBUTE solo si son verdaderas', () => {
    const p = propuesta()
    p.clases[0].atributos.push(
      { ...atributo('contador', 'int'), esEstatico: true },
      { ...atributo('codigo', 'string'), soloLectura: true },
      { ...atributo('ambas', 'string'), esEstatico: true, soloLectura: true },
      { ...atributo('falsas', 'string'), esEstatico: false, soloLectura: false },
    )
    const cmds = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId).comandos.filter((c) => c.type === 'ADD_ATTRIBUTE')
    const de = (n: string) => cmds.find((c) => c.payload.name === n)!.payload
    expect(de('contador')).toMatchObject({ isStatic: true }); expect(de('contador')).not.toHaveProperty('readOnly')
    expect(de('codigo')).toMatchObject({ readOnly: true }); expect(de('codigo')).not.toHaveProperty('isStatic')
    expect(de('ambas')).toMatchObject({ isStatic: true, readOnly: true })
    for (const n of ['nombre', 'falsas']) {   // sin marcas o en false: ni la clave va
      expect(de(n)).not.toHaveProperty('isStatic'); expect(de(n)).not.toHaveProperty('readOnly')
    }
  })

  it('las marcas de metodo (estatico, abstracto) viajan en ADD_METHOD solo si son verdaderas', () => {
    const p = propuesta()
    const m = (nombre: string, extra = {}) => ({ nombre, tipoRetorno: 'void', parametros: [], yaExiste: false, ...extra })
    p.clases[0].metodos.push(m('crear', { esEstatico: true }), m('calcular', { esAbstracto: true }),
      m('ambos', { esEstatico: true, esAbstracto: true }), m('normal'))
    const cmds = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId).comandos.filter((c) => c.type === 'ADD_METHOD')
    const de = (n: string) => cmds.find((c) => c.payload.name === n)!.payload
    expect(de('crear')).toMatchObject({ isStatic: true }); expect(de('crear')).not.toHaveProperty('isAbstract')
    expect(de('calcular')).toMatchObject({ isAbstract: true }); expect(de('calcular')).not.toHaveProperty('isStatic')
    expect(de('ambos')).toMatchObject({ isStatic: true, isAbstract: true })
    expect(de('normal')).not.toHaveProperty('isStatic'); expect(de('normal')).not.toHaveProperty('isAbstract')
  })

  it('los comandos con marcas, aplicados al modelo, dejan isStatic/readOnly/isAbstract en los miembros', () => {
    const p = propuesta()
    p.clases[0].atributos.push({ ...atributo('contador', 'int'), esEstatico: true, soloLectura: true })
    p.clases[0].metodos.push({ nombre: 'crear', tipoRetorno: 'void', parametros: [], yaExiste: false, esEstatico: true, esAbstracto: true })
    let modelo: EstadoModelo = estadoVacio('d')
    planDeImportacion(revisionDe(p), modelo, nuevoId).comandos.forEach((c, i) => {
      modelo = aplicarOperacion(modelo, { type: c.type, payload: c.payload, sequenceNumber: i + 1 } as unknown as AppliedOperation)
    })
    const cliente = modelo.classes.find((c) => c.name === 'Cliente')!
    expect(cliente.attributes.find((a) => a.name === 'contador')).toMatchObject({ isStatic: true, readOnly: true })
    expect(cliente.methods.find((x) => x.name === 'crear')).toMatchObject({ isStatic: true, isAbstract: true })
  })

  it('los metodos se comparan por firma: una sobrecarga entra, la misma firma no (T-05)', () => {
    const p = propuesta()
    const metodo = (nombre: string, tipo: string) =>
      ({ nombre, tipoRetorno: 'void', parametros: [{ nombre: 'valor', tipo }], yaExiste: false })
    p.clases[0].metodos.push(metodo('pagar', 'int'), metodo('pagar', 'string'), metodo('pagar', 'int'))
    const plan = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId)
    const pagos = plan.comandos.filter((c) => c.type === 'ADD_METHOD' && c.payload.name === 'pagar')
    expect(pagos.map((c) => (c.payload.params as { type: string }[])[0].type)).toEqual(['int', 'string'])
    expect(plan.avisos.some((a) => a.includes('pagar(int) ya existe'))).toBe(true)
  })

  it('las clases van antes que los atributos que las usan', () => {
    const tipos = planDeImportacion(revisionDe(propuesta()), estadoVacio('d'), nuevoId).comandos.map((c) => c.type)
    expect(tipos.indexOf('ADD_ATTRIBUTE')).toBeGreaterThan(tipos.lastIndexOf('CREATE_CLASS'))
  })

  it('una clase que ya existe no se crea: se le agregan solo los atributos que le faltan', () => {
    const p = propuesta()
    p.clases[0].atributos.push(atributo('email', 'string'))
    const plan = planDeImportacion(revisionDe(p), conClase('cliente', ['Nombre']), nuevoId)

    expect(plan.comandos.filter((c) => c.type === 'CREATE_CLASS').map((c) => c.payload.name)).toEqual(['Pedido'])
    const agregados = plan.comandos.filter((c) => c.type === 'ADD_ATTRIBUTE' && c.payload.classId === 'existente-cliente')
    expect(agregados.map((c) => c.payload.name)).toEqual(['email'])
    // Sigue la numeracion de la clase existente.
    expect(agregados[0].payload.ordinal).toBe(1)
    expect(plan.avisos.some((a) => a.includes('ya existe'))).toBe(true)
  })

  it('la FK hacia una clase existente apunta a su id real, no al reservado', () => {
    const plan = planDeImportacion(revisionDe(propuesta()), conClase('Cliente'), nuevoId)
    const relacion = plan.comandos.find((c) => c.type === 'CREATE_RELATION')!
    expect(relacion.payload.targetClassId).toBe('existente-Cliente')
  })

  it('si el archivo ya declara la relacion, la FK no la duplica', () => {
    const p = propuesta()
    p.relaciones.push({ claveOrigen: 'c', claveDestino: 'p', tipo: 'ASSOCIATION', nombre: null,
      multiplicidadOrigen: '1', multiplicidadDestino: '0..*', rolOrigen: null, rolDestino: null, identificadora: false })
    const plan = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId)
    expect(plan.conteo.relaciones).toBe(1)
  })

  it('lo destildado no entra, y una relacion hacia una clase omitida se avisa', () => {
    const r = revisionDe(propuesta())
    r.clases[0].incluir = false
    const plan = planDeImportacion(r, estadoVacio('d'), nuevoId)

    expect(plan.comandos.some((c) => c.payload.name === 'Cliente')).toBe(false)
    expect(plan.avisos.some((a) => a.includes('no se convierte en relacion'))).toBe(true)
  })

  it('las clases nuevas se ubican debajo de lo que ya esta dibujado', () => {
    const plan = planDeImportacion(revisionDe(propuesta()), conClase('Otra'), nuevoId)
    const ys = plan.comandos.filter((c) => c.type === 'CREATE_CLASS').map((c) => c.payload.y as number)
    // La existente llega hasta y = 300 + 80.
    expect(Math.min(...ys)).toBeGreaterThan(380)
  })

  it('las clases que el archivo dibuja conservan su disposicion (ADR-031)', () => {
    const p = propuesta()
    // Como en EA: Cliente a la izquierda, Pedido 300 px a la derecha y 100 mas abajo, cajas de 100 px.
    p.clases[0].posicion = { x: 50, y: 40, ancho: 100, alto: 70 }
    p.clases[1].posicion = { x: 350, y: 140, ancho: 100, alto: 70 }
    const plan = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId)
    const [cliente, pedido] = plan.comandos.filter((c) => c.type === 'CREATE_CLASS').map((c) => c.payload)

    expect(cliente).toMatchObject({ x: 160, y: 120, width: 170 })
    // Se agranda en la misma proporcion que el ancho (170 / 100), para no encimarlas.
    expect(pedido).toMatchObject({ x: 160 + 300 * 1.7, y: 120 + 100 * 1.7 })
  })

  it('lo que el archivo no dibuja va a la grilla, debajo de lo dibujado', () => {
    const p = propuesta()
    p.clases[0].posicion = { x: 0, y: 0, ancho: 170, alto: 200 }
    const plan = planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId)
    const [cliente, pedido] = plan.comandos.filter((c) => c.type === 'CREATE_CLASS').map((c) => c.payload)

    expect(cliente).toMatchObject({ x: 160, y: 120 })
    expect(pedido.y as number).toBeGreaterThanOrEqual(120 + 200)
    expect(pedido).not.toHaveProperty('width')
  })
})

describe('metodos (REGLA 6): no se descartan', () => {
  const conMetodo = () => {
    const p = propuesta()
    p.clases[1].metodos = [
      { nombre: 'reservar', tipoRetorno: 'boolean', parametros: [{ nombre: 'dias', tipo: 'int' }], yaExiste: false },
    ]
    return p
  }

  it('un metodo arranca tildado y entra como ADD_METHOD en el mismo BATCH', () => {
    const r = revisionDe(conMetodo())
    expect(r.clases[1].metodos[0].incluir).toBe(true)

    const plan = planDeImportacion(r, estadoVacio('d'), nuevoId)
    const metodo = plan.comandos.find((c) => c.type === 'ADD_METHOD')!
    expect(metodo.payload).toMatchObject({
      classId: 'nuevo-pedido', name: 'reservar', returnType: 'boolean',
      params: [{ name: 'dias', type: 'int' }],
    })
    expect(plan.conteo.metodos).toBe(1)
  })

  it('un metodo que la clase existente ya tiene arranca destildado y no se duplica', () => {
    const p = conMetodo()
    p.clases[1].metodos[0] = { ...p.clases[1].metodos[0], yaExiste: true }
    const r = revisionDe(p)
    expect(r.clases[1].metodos[0].incluir).toBe(false)

    const plan = planDeImportacion(r, estadoVacio('d'), nuevoId)
    expect(plan.comandos.some((c) => c.type === 'ADD_METHOD')).toBe(false)
  })
})

describe('BATCH en el espejo del cliente', () => {
  it('aplica todos los cambios del lote como una sola operacion', () => {
    const plan = planDeImportacion(revisionDe(propuesta()), estadoVacio('d'), nuevoId)
    const op: AppliedOperation = {
      opId: 'lote', seq: 7, type: 'BATCH', origin: 'XMI_IMPORT', userId: null, ts: '',
      payload: { descripcion: 'm.json', comandos: plan.comandos },
    }

    const estado = aplicarOperacion(estadoVacio('d'), op)

    expect(estado.classes.map((c) => c.name)).toEqual(['Cliente', 'Pedido'])
    expect(estado.classes[1].attributes.map((a) => a.name)).toEqual(['fecha'])
    expect(estado.relationships).toHaveLength(1)
  })
})

describe('planDeImportacion: direccion, navegabilidad e id externo (ADR-014, rebanadas d, e y f)', () => {
  const rica = (): PropuestaDeImportacion => {
    const p = propuesta()
    p.clases[0].idExterno = 'EAID_CLIENTE'
    p.clases[0].atributos[0] = { ...atributo('nombre', 'string'), idExterno: 'EAID_NOMBRE' } as never
    p.clases[0].metodos = [{
      nombre: 'buscar', tipoRetorno: 'void', yaExiste: false, idExterno: 'EAID_BUSCAR',
      parametros: [
        { nombre: 'a', tipo: 'int' },
        { nombre: 'b', tipo: 'int', direccion: 'in' },
        { nombre: 'c', tipo: 'int', direccion: 'OUT' },
        { nombre: 'd', tipo: 'int', direccion: 'inout' },
      ],
    }]
    p.relaciones = [{
      claveOrigen: 'p', claveDestino: 'c', tipo: 'ASSOCIATION', nombre: null, multiplicidadOrigen: null,
      multiplicidadDestino: null, rolOrigen: null, rolDestino: null, identificadora: false,
      navegableOrigen: false, navegableDestino: true, idExterno: 'EAID_REL',
    }]
    return p
  }
  const plan = (p: PropuestaDeImportacion) => planDeImportacion(revisionDe(p), estadoVacio('d'), nuevoId)
  const de = (p: ReturnType<typeof plan>, type: string) => p.comandos.filter((c) => c.type === type)

  it('la clase, el atributo, el metodo y la relacion llevan su externalId', () => {
    const r = plan(rica())
    expect(de(r, 'CREATE_CLASS')[0].payload.externalId).toBe('EAID_CLIENTE')
    expect(de(r, 'ADD_ATTRIBUTE')[0].payload.externalId).toBe('EAID_NOMBRE')
    expect(de(r, 'ADD_METHOD')[0].payload.externalId).toBe('EAID_BUSCAR')
    expect(de(r, 'CREATE_RELATION')[0].payload.externalId).toBe('EAID_REL')
  })

  it('la direccion de cada parametro pasa: out e inout se mandan, in (o ausente) no', () => {
    const params = de(plan(rica()), 'ADD_METHOD')[0].payload.params as Record<string, unknown>[]
    expect(params).toEqual([
      { name: 'a', type: 'int' }, { name: 'b', type: 'int' },
      { name: 'c', type: 'int', direction: 'out' }, { name: 'd', type: 'int', direction: 'inout' },
    ])
  })

  it('la navegabilidad pasa con true y con false', () => {
    expect(de(plan(rica()), 'CREATE_RELATION')[0].payload)
      .toMatchObject({ sourceNavigable: false, targetNavigable: true })
  })

  it('null o ausente es "sin especificar": no se mandan las claves', () => {
    const p = rica()
    p.relaciones[0] = { ...p.relaciones[0], navegableOrigen: null, navegableDestino: undefined }
    const payload = de(plan(p), 'CREATE_RELATION')[0].payload
    expect(payload).not.toHaveProperty('sourceNavigable')
    expect(payload).not.toHaveProperty('targetNavigable')
  })

  it('una propuesta sin nada de esto (la de siempre) no agrega ninguna clave', () => {
    const r = plan(propuesta())
    for (const c of r.comandos) expect(c.payload).not.toHaveProperty('externalId')
  })

  it('un id vacio o de mas de 255 caracteres se omite en vez de romper el lote', () => {
    const p = rica()
    p.clases[0].idExterno = ''
    p.relaciones[0].idExterno = 'x'.repeat(256)
    const r = plan(p)
    expect(de(r, 'CREATE_CLASS')[0].payload).not.toHaveProperty('externalId')
    expect(de(r, 'CREATE_RELATION')[0].payload).not.toHaveProperty('externalId')
  })

  it('aplicado al modelo, la direccion, la navegabilidad y el id quedan en el diagrama', () => {
    let estado = estadoVacio('d')
    const r = planDeImportacion(revisionDe(rica()), estado, nuevoId)
    r.comandos.forEach((c, i) => {
      estado = aplicarOperacion(estado, {
        opId: `o${i}`, seq: i, type: c.type, origin: 'MOUSE', payload: c.payload, userId: 'u', ts: '',
      } as AppliedOperation)
    })
    const cliente = estado.classes.find((c) => c.name === 'Cliente')!
    expect(cliente.externalId).toBe('EAID_CLIENTE')
    expect(cliente.methods[0].params[2].direction).toBe('out')
    expect(cliente.methods[0].externalId).toBe('EAID_BUSCAR')
    expect(estado.relationships[0]).toMatchObject({ sourceNavigable: false, targetNavigable: true, externalId: 'EAID_REL' })
  })
})
