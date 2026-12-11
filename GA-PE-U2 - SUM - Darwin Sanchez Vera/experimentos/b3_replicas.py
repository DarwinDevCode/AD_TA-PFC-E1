"""B3: latencia y rendimiento con una y tres réplicas detrás del gateway Nginx."""
import argparse
import csv
import io
import json
import statistics
import time
import urllib.error
import urllib.request
from pathlib import Path

from comun import DATOS, PROYECTO, PUERTO, RAIZ, SOLICITUD, compose, docker, nuevo_csv, token

IMAGEN_CLIENTE = "python:3.12.10-slim-bookworm"
RUTA = f"/api/v1/evaluaciones?solicitudId={SOLICITUD}"
COLUMNAS = ["replicas", "repeticion", "cliente", "inicio_ms", "latencia_ms", "estado_http", "replica"]


def solicitar(jwt, ruta=RUTA, cuerpo=None, espera=10):
    cabeceras = {"Authorization": f"Bearer {jwt}", "Content-Type": "application/json"}
    solicitud = urllib.request.Request(f"http://127.0.0.1:{PUERTO}{ruta}", data=cuerpo, headers=cabeceras)
    try:
        with urllib.request.urlopen(solicitud, timeout=espera) as respuesta:
            return respuesta.status, respuesta.headers.get("X-Replica", "")
    except urllib.error.HTTPError as error:
        return error.code, error.headers.get("X-Replica", "")
    except OSError:
        return 0, ""


def sembrar(jwt):
    cuerpo = json.dumps({"solicitudId": SOLICITUD, "calificacion": 8.5,
                         "observaciones": "Registro usado como dato de lectura en B3."}).encode()
    estado, _ = solicitar(jwt, "/api/v1/evaluaciones", cuerpo)
    if estado not in (201, 409):
        raise SystemExit(f"No se pudo registrar la evaluación de B3: HTTP {estado}")


def esperar_replicas(jwt, esperadas):
    inicio = time.perf_counter()
    while time.perf_counter() - inicio < 120:
        respuestas = [solicitar(jwt, espera=2) for _ in range(30)]
        if all(estado == 200 for estado, _ in respuestas) and len({r for _, r in respuestas}) == esperadas:
            return
        time.sleep(1)
    raise SystemExit(f"El gateway no reparte entre {esperadas} réplicas")


def medir(jwt, args):
    salida = docker("run", "--rm", "--network", f"{PROYECTO}_frontal", "-e", f"TOKEN={jwt}",
                    "-v", f"{RAIZ / 'experimentos'}:/experimentos:ro", IMAGEN_CLIENTE,
                    "python", "/experimentos/carga.py", "--url", f"http://gateway:8080{RUTA}",
                    "--solicitudes", str(args.solicitudes), "--clientes", str(args.clientes),
                    "--calentamiento", str(args.calentamiento))
    return list(csv.DictReader(io.StringIO(salida)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repeticiones", type=int, default=5)
    parser.add_argument("--solicitudes", type=int, default=5000)
    parser.add_argument("--clientes", type=int, default=20)
    parser.add_argument("--calentamiento", type=int, default=6000)
    parser.add_argument("--salida", type=Path, default=DATOS / "b3_replicas.csv")
    args = parser.parse_args()

    jwt = token()
    compose("up", "-d", "--build", "--wait", "bd-evaluaciones", "evaluaciones", "gateway")
    sembrar(jwt)
    archivo, escritor = nuevo_csv(args.salida, COLUMNAS)
    try:
        for repeticion in range(1, args.repeticiones + 1):
            for replicas in ((1, 3) if repeticion % 2 else (3, 1)):
                compose("up", "-d", "--wait", "--no-deps", "--force-recreate",
                        "--scale", f"evaluaciones={replicas}", "evaluaciones")
                esperar_replicas(jwt, replicas)
                filas = medir(jwt, args)
                for fila in filas:
                    escritor.writerow([replicas, repeticion, *(fila[columna] for columna in COLUMNAS[2:])])
                archivo.flush()
                latencias = [float(fila["latencia_ms"]) for fila in filas]
                errores = sum(fila["estado_http"] != "200" for fila in filas)
                print(f"{replicas} réplica(s) r{repeticion}: media {statistics.fmean(latencias):.1f} ms, "
                      f"errores {errores}", flush=True)
    finally:
        archivo.close()
        compose("down")


if __name__ == "__main__":
    main()
