import 'package:colabmodel_app/visor/modelo.dart';
import 'package:flutter_test/flutter_test.dart';

/// Contrato UML 2.5.1 v1, rebanadas (d), (e) y (f) (D-15): direction del parametro, navegabilidad de la
/// relacion e identificador externo. Aplicar las operaciones en el visor es de Pedro (aplicar_operacion.dart).
void main() {
  test('un parametro sin direction (snapshot anterior a V15) se lee como in', () {
    final m = UmlMethod({
      'id': 'm',
      'name': 'buscar',
      'params': [
        {'name': 'isbn', 'type': 'string'},
        {'name': 'r', 'type': 'Libro', 'direction': 'out'},
        {'name': 'x', 'type': 'int', 'direction': 'inout'},
      ],
    });
    expect(m.direccionDelParametro(0), 'in');
    expect(m.direccionDelParametro(1), 'out');
    expect(m.direccionDelParametro(2), 'inout');
    expect(m.direccionDelParametro(9), 'in');
  });

  test('la navegabilidad distingue sin especificar, true y false', () {
    final sin = UmlRelationship({'id': 'r', 'sourceClassId': 'a', 'targetClassId': 'b'});
    final nula = UmlRelationship({'id': 'r', 'sourceClassId': 'a', 'targetClassId': 'b', 'sourceNavigable': null});
    final con = UmlRelationship({
      'id': 'r',
      'sourceClassId': 'a',
      'targetClassId': 'b',
      'sourceNavigable': false,
      'targetNavigable': true,
    });
    expect(sin.sourceNavigable, isNull);
    expect(nula.sourceNavigable, isNull);
    expect(con.sourceNavigable, isFalse);
    expect(con.targetNavigable, isTrue);
  });

  test('mezclar un UPDATE_RELATION con null vuelve a sin especificar', () {
    final r = UmlRelationship({'id': 'r', 'sourceClassId': 'a', 'targetClassId': 'b', 'targetNavigable': true});
    expect(r.mezclar({'targetNavigable': null}).targetNavigable, isNull);
  });

  test('el identificador externo se lee en las cuatro entidades y sobrevive a ir y volver por JSON', () {
    final clase = UmlClass.desdeJson({
      'id': 'c',
      'name': 'Libro',
      'externalId': 'EAID_1',
      'attributes': [
        {'id': 'a', 'name': 't', 'externalId': 'EAID_2'},
      ],
      'methods': [
        {'id': 'm', 'name': 'buscar', 'externalId': 'EAID_3'},
      ],
    });
    final rel = UmlRelationship({'id': 'r', 'sourceClassId': 'c', 'targetClassId': 'c', 'externalId': 'EAID_4'});

    final releida = UmlClass.desdeJson(clase.aJson());
    expect(releida.externalId, 'EAID_1');
    expect(releida.attributes.single.externalId, 'EAID_2');
    expect(releida.methods.single.externalId, 'EAID_3');
    expect(rel.externalId, 'EAID_4');
  });

  test('sin identificador externo es null', () {
    final clase = UmlClass.desdeJson({'id': 'c', 'name': 'Libro'});
    expect(clase.externalId, isNull);
    expect(clase.copiar(name: 'Otro').externalId, isNull);
  });

  test('ADD_METHOD y CREATE_RELATION aplicados en el visor conservan los campos nuevos', () {},
      skip: 'Pedro: aplicar_operacion.dart copia campo por campo y descarta direction, navegabilidad y externalId');
}
