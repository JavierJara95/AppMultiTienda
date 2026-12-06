"""Prueba real HTTP SOLO contra el servicio local aislado de compose.pruebas.yaml.
Crea cuentas y producto de prueba; no usar contra producción. No imprime claves ni tokens.
"""
import base64
import getpass
import json
import secrets
import urllib.request
import urllib.error
import uuid

BASE = 'http://127.0.0.1:8080'

def llamada(metodo, ruta, datos=None, auth=None, esperado=200, base=BASE):
    headers = {'Accept': 'application/json'}
    if auth:
        headers['Authorization'] = auth
    if datos is not None:
        headers['Content-Type'] = 'application/json'
    req = urllib.request.Request(base + ruta, None if datos is None else json.dumps(datos).encode(), headers, method=metodo)
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            codigo, cuerpo = resp.status, resp.read()
    except urllib.error.HTTPError as exc:
        codigo, cuerpo = exc.code, exc.read()
    assert codigo == esperado, f'{metodo} {ruta}: HTTP {codigo}, esperado {esperado}'
    return json.loads(cuerpo) if cuerpo and codigo < 300 else None

def login(nombre, clave, esperado=200):
    auth = 'Basic ' + base64.b64encode(f'{nombre}:{clave}'.encode()).decode()
    resultado = llamada('POST', '/api/sesion/token', auth=auth, esperado=esperado)
    return 'Bearer ' + resultado['token'] if resultado else None

def ok(texto):
    print('OK:', texto)

def main():
    if input('¿Confirmas que 8080 es el servicio AISLADO de compose.pruebas.yaml? (SI): ') != 'SI':
        raise SystemExit('Cancelado')
    admin = login('admin', getpass.getpass('Clave del admin local: '))
    sufijo = uuid.uuid4().hex[:8]
    clave = secrets.token_urlsafe(18)
    nueva = secrets.token_urlsafe(18)
    recuperada = secrets.token_urlsafe(18)
    nombres = {r: r.lower() + '.' + sufijo for r in ('OPERADOR', 'ENCARGADO', 'GERENCIA')}
    for rol, permisos in {'OPERADOR':['movimiento','conteo'], 'ENCARGADO':['movimiento','conteo','resolver','reposicion'], 'GERENCIA':['reportes']}.items():
        llamada('POST','/api/usuarios',{'nombre':nombres[rol], 'clave':clave, 'rol':rol,'permisos':permisos}, admin, 201)
        t = login(nombres[rol], clave)
        assert llamada('GET','/api/sesion', auth=t)['rol'] == rol
    ok('Cuatro roles y registro administrativo')
    operador = login(nombres['OPERADOR'], clave)
    gerencia = login(nombres['GERENCIA'], clave)
    llamada('GET','/api/usuarios',auth=operador,esperado=403)
    llamada('PUT','/api/mi-cuenta/perfil',{'nombreVisible':'Operador Demo','correo':'operador@example.com'},operador)
    assert llamada('GET','/api/mi-cuenta/perfil',auth=operador)['nombreVisible'] == 'Operador Demo'
    ok('Perfil guardado y permisos de servidor')
    llamada('PUT','/api/mi-cuenta/clave',{'actual':'Incorrecta','nueva':nueva},operador,400)
    llamada('PUT','/api/mi-cuenta/clave',{'actual':clave,'nueva':nueva},operador,204)
    llamada('GET','/api/sesion',auth=operador,esperado=401)
    login(nombres['OPERADOR'],clave,401)
    operador = login(nombres['OPERADOR'],nueva)
    ok('Contraseña anterior rechazada, nueva aceptada y token revocado')
    codigo = llamada('POST',f'/api/usuarios/{nombres["OPERADOR"]}/recuperacion',auth=admin)['codigo']
    solicitud = {'usuario':nombres['OPERADOR'],'codigo':codigo,'nueva':recuperada}
    llamada('POST','/api/recuperacion/confirmar',solicitud,esperado=204)
    llamada('POST','/api/recuperacion/confirmar',solicitud,esperado=400)
    login(nombres['OPERADOR'],nueva,401)
    operador = login(nombres['OPERADOR'],recuperada)
    ok('Recuperación sin sesión, código de un solo uso')
    sku = 'DEMO-'+sufijo.upper()
    prefijo = '780' + str(secrets.randbelow(10**9)).zfill(9)
    control = (10 - sum(int(c)*(1 if i % 2 == 0 else 3) for i,c in enumerate(prefijo)) % 10) % 10
    producto = {'sku':sku,'codigoBarras':prefijo+str(control),'nombre':'Producto de prueba','categoria':'Demo','unidad':'ud','ubicacion':'A-01','minimo':1,'sucursalesIds':['SUC-01']}
    llamada('POST','/api/inventario/catalogo?esNuevo=true',producto,admin)
    producto['nombre'] = 'Producto demo actualizado'
    llamada('POST','/api/inventario/catalogo?esNuevo=false',producto,admin)
    def existencia(token):
        snapshot = llamada('GET','/api/inventario',auth=token)
        return next(e for e in snapshot['existencias'] if e['producto']['sku'] == sku and e['tiendaId'] == 'SUC-01')
    e = existencia(operador)
    assert e['producto']['codigoBarras'] == producto['codigoBarras'] and e['cantidad'] == 0
    def movimiento(tipo, cantidad, version, esperado=200):
        return llamada('POST','/api/inventario/movimientos',{'tiendaId':'SUC-01','sku':sku,'tipo':tipo,'cantidad':cantidad,'motivo':'Prueba de integración','referencia':'DEMO','version':version,'idempotencyKey':str(uuid.uuid4())},operador,esperado)
    movimiento('ENTRADA',5,e['version'])
    e = existencia(operador); assert e['cantidad'] == 5
    movimiento('SALIDA',2,e['version'])
    e = existencia(operador); assert e['cantidad'] == 3
    movimiento('SALIDA',4,e['version'],400)
    assert existencia(admin)['cantidad'] == 3
    ok('Alta/edición, código de barras registrado, entradas/salidas y saldo persistido')
    # Gerencia consulta su inventario visible desde el backend principal.
    # Android construye el reporte PDF/CSV a partir de esos movimientos.
    snapshot_gerencia = llamada('GET', '/api/inventario', auth=gerencia)
    assert any(m['sku'] == sku and m['tiendaId'] == 'SUC-01'
               for m in snapshot_gerencia['movimientos'])
    ok('Gerencia puede consultar movimientos desde el backend principal')
    llamada('DELETE','/api/sesion/token',auth=operador,esperado=204)
    llamada('GET','/api/sesion',auth=operador,esperado=401)
    ok('Cierre de sesión revoca token')
    print('Integración HTTP superada. Pendiente: escaneo físico, pantallas, DataStore, API externa, firma y cobertura Android.')
    print('Los registros de prueba permanecen en la base aislada; no se modificó producción.')

if __name__ == '__main__':
    main()
