"""Importa el inventario de UNA instalación anterior a un destino sin operaciones."""
import argparse
from datetime import datetime
import getpass
import json
import sqlite3
from pathlib import Path

import psycopg


def importar(archivo, conexion):
    with sqlite3.connect(archivo.resolve().as_uri() + "?mode=ro", uri=True) as origen:
        filas = dict(origen.execute("SELECT clave,json FROM estado_multitienda"))
    if "snapshot" not in filas:
        raise ValueError("Esta copia no tiene movimientos guardados. El servidor incluye el catálogo inicial.")
    estado = json.loads(filas["snapshot"])
    for campo in ("sucursales", "existencias", "movimientos", "conteos", "reposiciones", "eventos"):
        if not isinstance(estado.get(campo), list):
            raise ValueError("Inventario incompleto: " + campo)
    eventos = estado["eventos"]
    with conexion.cursor() as cur:
        cur.execute("SELECT modificado FROM inventario_estado WHERE id=1 FOR UPDATE")
        if cur.fetchone() != (False,):
            raise ValueError("El destino ya tiene operaciones o una importación. No se sobrescribió.")
        cur.execute("UPDATE inventario_estado SET contenido=%s, modificado=true WHERE id=1",
                    (filas["snapshot"],))
        for clave, valor in filas.items():
            if clave.startswith("pref:"):
                nombre = clave.removeprefix("pref:")
                partes = nombre.split(":")
                if len(partes) >= 2:
                    cur.execute("""INSERT INTO inventario_preferencias(actor,clave,valor)
                        SELECT nombre,%s,%s FROM cuentas WHERE nombre=%s
                        ON CONFLICT DO NOTHING""", (nombre, valor, partes[1]))
                    if cur.rowcount == 0:
                        print("Preferencia omitida (cuenta ausente o valor ya presente):", nombre)
            elif clave.startswith("idempotente:"):
                firma, resultado = valor.split("\n", 1)
                r = json.loads(resultado)
                if "decisionId" in r.get("conteo", {}):
                    tipo, actor = "Resolucion", r["conteo"]["resolutorId"]
                elif "destinoId" in r:
                    tipo, actor = "Reposicion", r["actorId"]
                elif "contado" in r:
                    tipo, actor = "Conteo", r["actorId"]
                elif "nuevoSaldo" in r:
                    tipo, actor = "Movimiento", r["actorId"]
                else:
                    tipo = "Sucursal"
                    candidatos = [e for e in eventos if e["tipo"] == "SUCURSAL"
                                  and e["tiendaId"] == r["id"] and e["resultado"] == ("ACTIVA" if r["activa"] else "INACTIVA")]
                    def instante(texto):
                        return datetime.fromisoformat(texto.replace("Z", "+00:00"))
                    fecha = instante(r["actualizadaUtc"])
                    actor = min((e for e in candidatos if instante(e["instanteUtc"]) >= fecha),
                                key=lambda e: instante(e["instanteUtc"]))["actorId"]
                # Gson del cliente antiguo y Jackson del servidor pueden escapar caracteres distintos.
                inicio_json = firma.find("{")
                if inicio_json >= 0:
                    firma = firma[:inicio_json] + json.dumps(json.loads(firma[inicio_json:]),
                                                             ensure_ascii=False, separators=(",", ":"))
                cur.execute("INSERT INTO inventario_recibos(actor,llave,firma,resultado) VALUES(%s,%s,%s,%s)",
                            (actor, clave.removeprefix("idempotente:"), tipo + ":" + firma, resultado))
    print(len(estado["existencias"]), "existencias;", len(estado["movimientos"]), "movimientos.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("copia", type=Path)
    args = parser.parse_args()
    url = getpass.getpass("External Database URL de Render (entrada oculta): ")
    with psycopg.connect(url, sslmode="require") as conexion:
        importar(args.copia, conexion)
    print("Importación confirmada en PostgreSQL.")
