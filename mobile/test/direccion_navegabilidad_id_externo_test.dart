import 'package:colabmodel_app/editor/comando.dart';
import 'package:colabmodel_app/editor/contrato_editor.dart';
import 'package:colabmodel_app/visor/aplicar_operacion.dart';
import 'package:colabmodel_app/visor/dibujo_clases.dart';
import 'package:colabmodel_app/visor/modelo.dart';
import 'package:colabmodel_app/visor/sincronizador.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'editor/controlador_editor_test.dart' show Banco, bombear, json, snapshot;

/// Rebanadas d, e y f del contrato v1 (ADR-014, 2026-11-13): direccion de los parametros,
/// navegabilidad e identificador externo, en el movil.

OperacionAplicada op(String t, Map<String, dynamic> p) => OperacionAplicada(opId: 'o', seq: 1, type: t, payload: p);

UmlRelationship rel(String kind, {bool? origen, bool? destino}) => UmlRelationship({
      'id': 'r',
      'sourceClassId': 'a',
      'targetClassId': 'b',
      'kind': kind,
      if (origen != null) 'sourceNavigable': origen,
      if (destino != null) 'targetNavigable': destino,
    });

/// El snapshot de los tests del editor, con un metodo de dos parametros y una relacion navegable.
Map<String, dynamic> snapshotConMarcas({Map<String, dynamic>? relacion}) {
  final s = snapshot();
  s['relationships'] = List<dynamic>.of(s['relationships'] as List);
  final clase = (s['classes'] as List).first as Map<String, dynamic>;
  clase['externalId'] = 'EAID_C';
  clase['methods'] = [
    {
      'id': 'm1',
      'name': 'leer',
      'returnType': 'void',
      'ordinal': 0,
      'params': [
        {'name': 'x', 'type': 'int'},
        {'name': 'y', 'type': 'int', 'direction': 'out'},
      ],
    }
  ];
  (s['relationships'] as List<dynamic>)[0] = <String, dynamic>{
    'id': 'r1',
    'sourceClassId': 'c1',
    'targetClassId': 'c2',
    'kind': 'ASSOCIATION',
    ...?relacion,
  };
  return s;
}

Banco bancoCon(Map<String, dynamic> snap) =>
    Banco(responder: (r) async => json(r.url.path.endsWith('/operations') ? [] : snap));

void main() {
  group('modelo: lectura con valores por defecto', () {
    test('un parametro sin direction es in; out e inout se respetan; return y basura son in', () {
      expect(direccionDeParametro({'name': 'x'}), 'in');
      expect(direccionDeParametro({'direction': 'OUT'}), 'out');
      expect(direccionDeParametro({'direction': 'inout'}), 'inout');
      expect(direccionDeParametro({'direction': 'return'}), 'in');
      expect(direccionDeParametro('no es un mapa'), 'in');
    });

    test('un snapshot anterior (sin navegabilidad ni externalId) se lee como sin especificar y sin id', () {
      final c = UmlClass.desdeJson({
        'id': 'c',
        'name': 'X',
        'methods': [
          {'id': 'm', 'name': 'f', 'params': []}
        ]
      });
      expect(c.externalId, isNull);
      expect(c.methods.single.externalId, isNull);
      expect(rel('ASSOCIATION').sourceNavigable, isNull);
      expect(rel('ASSOCIATION').externalId, isNull);
    });

    test('lo que trae el snapshot se lee y sobrevive a ir y volver por JSON', () {
      final c = UmlClass.desdeJson({
        'id': 'c',
        'name': 'X',
        'externalId': 'EAID_C',
        'attributes': [
          {'id': 'a', 'name': 'n', 'externalId': 'EAID_A'}
        ],
        'methods': [
          {
            'id': 'm',
            'name': 'f',
            'externalId': 'EAID_M',
            'params': [
              {'name': 'p', 'type': 'int', 'direction': 'inout'},
              {'name': 'q', 'type': 'int'}
            ]
          }
        ],
      });
      final releida = UmlClass.desdeJson(c.aJson());
      expect(releida.externalId, 'EAID_C');
      expect(releida.attributes.single.externalId, 'EAID_A');
      expect(releida.methods.single.externalId, 'EAID_M');
      expect(releida.methods.single.direcciones, ['inout', 'in']);
      final r = UmlRelationship({'id': 'r', 'sourceNavigable': false, 'targetNavigable': true, 'externalId': 'EAID_R'});
      expect(r.sourceNavigable, isFalse);
      expect(r.targetNavigable, isTrue);
      expect(r.externalId, 'EAID_R');
    });

    test('un externalId vacio no cuenta', () {
      expect(UmlClass.desdeJson({'id': 'c', 'name': 'X', 'externalId': ''}).externalId, isNull);
    });
  });

  group('aplicar operaciones', () {
    test('CREATE_CLASS, ADD_ATTRIBUTE y ADD_METHOD conservan el externalId; sin el, no hay clave', () {
      var e = EstadoModelo.vacio('d');
      e = aplicarOperacion(e, op('CREATE_CLASS', {'classId': 'c', 'name': 'X', 'externalId': 'C1'}));
      e = aplicarOperacion(e, op('ADD_ATTRIBUTE', {'attributeId': 'a', 'classId': 'c', 'name': 'n', 'externalId': 'A1'}));
      e = aplicarOperacion(e, op('ADD_METHOD', {'methodId': 'm', 'classId': 'c', 'name': 'f', 'externalId': 'M1'}));
      e = aplicarOperacion(e, op('ADD_METHOD', {'methodId': 'm2', 'classId': 'c', 'name': 'g'}));
      final c = e.classes.single;
      expect(c.externalId, 'C1');
      expect(c.attributes.single.externalId, 'A1');
      expect(c.methods.first.externalId, 'M1');
      expect(c.methods.last.datos.containsKey('externalId'), isFalse);
    });

    test('CREATE_RELATION conserva la navegabilidad (incluido false) y el id; UPDATE_RELATION con null la limpia', () {
      var e = EstadoModelo.vacio('d');
      e = aplicarOperacion(
          e,
          op('CREATE_RELATION', {
            'relationId': 'r',
            'sourceClassId': 'a',
            'targetClassId': 'b',
            'kind': 'ASSOCIATION',
            'sourceNavigable': false,
            'targetNavigable': true,
            'externalId': 'EAID_R',
          }));
      expect(e.relationships.single.sourceNavigable, isFalse);
      expect(e.relationships.single.targetNavigable, isTrue);
      expect(e.relationships.single.externalId, 'EAID_R');
      e = aplicarOperacion(
          e,
          op('UPDATE_RELATION', {
            'relationId': 'r',
            'sourceNavigable': null,
            'esperado': {'sourceNavigable': false}
          }));
      expect(e.relationships.single.sourceNavigable, isNull);
      expect(e.relationships.single.targetNavigable, isTrue);
      expect(e.relationships.single.datos.containsKey('esperado'), isFalse);
    });

    test('UPDATE_METHOD reemplaza params con su direccion', () {
      var e = EstadoModelo.vacio('d');
      e = aplicarOperacion(e, op('CREATE_CLASS', {'classId': 'c', 'name': 'X'}));
      e = aplicarOperacion(
          e,
          op('ADD_METHOD', {
            'methodId': 'm',
            'classId': 'c',
            'name': 'f',
            'params': [
              {'name': 'p', 'type': 'int'}
            ]
          }));
      e = aplicarOperacion(
          e,
          op('UPDATE_METHOD', {
            'methodId': 'm',
            'params': [
              {'name': 'p', 'type': 'int', 'direction': 'inout'}
            ]
          }));
      expect(e.classes.single.methods.single.direcciones, ['inout']);
    });
  });

  group('dibujo', () {
    test('la firma antepone out/inout y omite in', () {
      final m = UmlMethod({
        'id': 'm',
        'name': 'leer',
        'returnType': 'void',
        'params': [
          {'name': 'x', 'type': 'int'},
          {'name': 'y', 'type': 'int', 'direction': 'in'},
          {'name': 'z', 'type': 'int', 'direction': 'out'},
          {'name': 'w', 'type': 'int', 'direction': 'inout'},
        ],
      });
      expect(firmaDeMetodoUml(m), '+ leer(x: int, y: int, out z: int, inout w: int): void');
    });

    test('flecha en el extremo navegable y cruz en el no navegable; nada si no se especifico', () {
      final r = marcasDeNavegabilidad(rel('ASSOCIATION', origen: false, destino: true));
      expect(r, (flechaInicio: false, flechaFin: true, cruzInicio: true, cruzFin: false));
      expect(marcasDeNavegabilidad(rel('ASSOCIATION')),
          (flechaInicio: false, flechaFin: false, cruzInicio: false, cruzFin: false));
    });

    test('el rombo no se tapa con la flecha, y la dependencia ya lleva la suya', () {
      expect(marcasDeNavegabilidad(rel('COMPOSITION', origen: true, destino: true)).flechaInicio, isFalse);
      expect(marcasDeNavegabilidad(rel('COMPOSITION', origen: true, destino: true)).flechaFin, isTrue);
      expect(marcasDeNavegabilidad(rel('DEPENDENCY', destino: true)).flechaFin, isFalse);
    });

    test('generalizacion y realizacion no dibujan nada aunque traigan datos (V7)', () {
      for (final k in ['GENERALIZATION', 'REALIZATION']) {
        expect(marcasDeNavegabilidad(rel(k, origen: false, destino: true)),
            (flechaInicio: false, flechaFin: false, cruzInicio: false, cruzFin: false));
      }
    });

    testWidgets('el lienzo con navegabilidad y direcciones se dibuja sin fallar', (tester) async {
      var e = EstadoModelo.vacio('d');
      e = aplicarOperacion(e, op('CREATE_CLASS', {'classId': 'a', 'name': 'A', 'x': 20, 'y': 20}));
      e = aplicarOperacion(e, op('CREATE_CLASS', {'classId': 'b', 'name': 'B', 'x': 320, 'y': 20}));
      e = aplicarOperacion(
          e,
          op('ADD_METHOD', {
            'methodId': 'm',
            'classId': 'a',
            'name': 'leer',
            'params': [
              {'name': 'x', 'type': 'int', 'direction': 'out'}
            ]
          }));
      e = aplicarOperacion(
          e,
          op('CREATE_RELATION', {
            'relationId': 'r',
            'sourceClassId': 'a',
            'targetClassId': 'b',
            'kind': 'ASSOCIATION',
            'sourceNavigable': false,
            'targetNavigable': true,
          }));
      await tester.pumpWidget(MaterialApp(
        home: CustomPaint(
          size: const Size(800, 400),
          painter: DibujoClases(
            estado: e,
            bloqueos: const <String, Bloqueo>{},
            seleccionadosPorOtros: const {},
            colores: ColorScheme.fromSeed(seedColor: Colors.blue),
          ),
        ),
      ));
      expect(tester.takeException(), isNull);
    });
  });

  group('editor: comandos que se envian', () {
    Comando ultimo(Banco b) => b.canal.comandos.last;

    test('cambiar la direccion de un parametro manda la lista de params entera, con direction', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      b.editor.actualizarMetodo('m1', direcciones: ['inout', 'out']);
      expect(ultimo(b).type, CommandType.UPDATE_METHOD);
      expect(ultimo(b).payload['methodId'], 'm1');
      expect(ultimo(b).payload['params'], [
        {'name': 'x', 'type': 'int', 'direction': 'inout'},
        {'name': 'y', 'type': 'int', 'direction': 'out'},
      ]);
    });

    test('las mismas direcciones que ya tiene (ausente = in) no mandan nada', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      final antes = b.canal.comandos.length;
      b.editor.actualizarMetodo('m1', direcciones: ['in', 'out']);
      expect(b.canal.comandos.length, antes);
    });

    test('una direccion invalida o una lista de otro largo se frena en el editor (V6)', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      final antes = b.canal.comandos.length;
      b.editor.actualizarMetodo('m1', direcciones: ['return', 'out']);
      b.editor.actualizarMetodo('m1', direcciones: ['in']);
      expect(b.canal.comandos.length, antes);
      expect(b.editor.ultimoRechazo!.codigo, 'LOCAL');
    });

    test('la navegabilidad viaja como true, false o null explicito', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      b.editor.actualizarRelacion('r1',
          const CambiosRelacion(navegabilidadOrigen: Navegabilidad.noNavegable, navegabilidadDestino: Navegabilidad.navegable));
      expect(ultimo(b).payload, containsPair('sourceNavigable', false));
      expect(ultimo(b).payload, containsPair('targetNavigable', true));
      b.editor.actualizarRelacion('r1', const CambiosRelacion(navegabilidadOrigen: Navegabilidad.sinEspecificar));
      expect(ultimo(b).payload.containsKey('sourceNavigable'), isTrue);
      expect(ultimo(b).payload['sourceNavigable'], isNull);
      expect(ultimo(b).payload.containsKey('targetNavigable'), isFalse);
    });

    test('pasar a herencia una relacion con navegabilidad la limpia en el mismo comando (V7)', () async {
      final b = bancoCon(snapshotConMarcas(relacion: {'sourceNavigable': false}));
      addTearDown(b.cerrar);
      await b.iniciar();
      b.editor.actualizarRelacion('r1', const CambiosRelacion(tipo: TipoRelacion.herencia));
      expect(ultimo(b).payload['kind'], 'GENERALIZATION');
      expect(ultimo(b).payload.containsKey('sourceNavigable'), isTrue);
      expect(ultimo(b).payload['sourceNavigable'], isNull);
      expect(ultimo(b).payload['targetNavigable'], isNull);
    });

    test('pasar a herencia una relacion sin navegabilidad no agrega claves', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      b.editor.actualizarRelacion('r1', const CambiosRelacion(tipo: TipoRelacion.herencia));
      expect(ultimo(b).payload.containsKey('sourceNavigable'), isFalse);
    });

    test('el modelo del editor trae el externalId del snapshot', () async {
      final b = bancoCon(snapshotConMarcas());
      addTearDown(b.cerrar);
      await b.iniciar();
      await bombear();
      expect(b.editor.modelo!.classes.first.externalId, 'EAID_C');
    });
  });
}
