"""Generador de carga de B3: clientes concurrentes en lazo cerrado, cada uno en su propio proceso."""
import argparse
import csv
import http.client
import multiprocessing
import os
import sys
import time
from urllib.parse import urlsplit


def cliente(numero, url, token, cantidad, barrera, cola):
    partes = urlsplit(url)
    ruta = f"{partes.path}?{partes.query}" if partes.query else partes.path
    cabeceras = {"Authorization": f"Bearer {token}"}
    conexion = http.client.HTTPConnection(partes.hostname, partes.port, timeout=10)
    resultados = []
    barrera.wait()
    for _ in range(cantidad):
        inicio = time.perf_counter()
        try:
            conexion.request("GET", ruta, headers=cabeceras)
            respuesta = conexion.getresponse()
            respuesta.read()
            estado, replica = respuesta.status, respuesta.getheader("X-Replica", "")
        except (OSError, http.client.HTTPException):
            conexion.close()
            estado, replica = 0, ""
        resultados.append((numero, inicio, time.perf_counter() - inicio, estado, replica))
    conexion.close()
    cola.put(resultados)


def ejecutar(url, token, solicitudes, clientes):
    barrera = multiprocessing.Barrier(clientes)
    cola = multiprocessing.Queue()
    procesos = [multiprocessing.Process(target=cliente, args=(
        numero, url, token, solicitudes // clientes + (numero <= solicitudes % clientes), barrera, cola))
        for numero in range(1, clientes + 1)]
    for proceso in procesos:
        proceso.start()
    resultados = [fila for _ in procesos for fila in cola.get()]
    for proceso in procesos:
        proceso.join()
    return resultados


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", required=True)
    parser.add_argument("--solicitudes", type=int, required=True)
    parser.add_argument("--clientes", type=int, required=True)
    parser.add_argument("--calentamiento", type=int, default=0, help="Solicitudes previas que no se registran.")
    args = parser.parse_args()
    token = os.environ["TOKEN"]

    if args.calentamiento:
        ejecutar(args.url, token, args.calentamiento, args.clientes)
    resultados = ejecutar(args.url, token, args.solicitudes, args.clientes)
    origen = min(fila[1] for fila in resultados)
    escritor = csv.writer(sys.stdout, lineterminator="\n")
    escritor.writerow(["cliente", "inicio_ms", "latencia_ms", "estado_http", "replica"])
    for numero, inicio, duracion, estado, replica in sorted(resultados, key=lambda fila: fila[1]):
        escritor.writerow([numero, f"{(inicio - origen) * 1000:.3f}", f"{duracion * 1000:.3f}", estado, replica])


if __name__ == "__main__":
    main()
