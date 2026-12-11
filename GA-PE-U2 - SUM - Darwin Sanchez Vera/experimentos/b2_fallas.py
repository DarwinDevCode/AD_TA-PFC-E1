"""B2: respuesta de la API y del healthcheck ante fallas de la base de datos y del microservicio."""
import argparse
import json
import threading
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

from comun import DATOS, PUERTO, SOLICITUD, compose, docker, nuevo_csv, token

URL = f"http://127.0.0.1:{PUERTO}/api/v1/evaluaciones?solicitudId={SOLICITUD}"
COLUMNAS = ["escenario", "repeticion", "fecha", "t_s", "sonda", "estado_http", "codigo", "latencia_ms",
            "estado_contenedor", "salud", "reinicios", "detalle"]


class Observacion:
    def __init__(self, escritor, escenario, repeticion, contenedor, jwt):
        self.escritor, self.escenario, self.repeticion = escritor, escenario, repeticion
        self.contenedor, self.jwt = contenedor, jwt
        self.cerrojo = threading.Lock()
        self.activa = True
        self.origen = time.perf_counter()
        self.api = (0.0, None)
        self.estado = (0.0, None, None, 0)
        self.hilos = [threading.Thread(target=self.sondear_api), threading.Thread(target=self.sondear_contenedor)]

    def __enter__(self):
        for hilo in self.hilos:
            hilo.start()
        return self

    def __exit__(self, *_):
        self.activa = False
        for hilo in self.hilos:
            hilo.join()

    def registrar(self, sonda, **campos):
        fila = {"escenario": self.escenario, "repeticion": self.repeticion,
                "fecha": datetime.now(timezone.utc).isoformat(timespec="milliseconds"),
                "t_s": f"{time.perf_counter() - self.origen:.3f}", "sonda": sonda, **campos}
        with self.cerrojo:
            self.escritor.writerow([fila.get(columna, "") for columna in COLUMNAS])

    def sondear_api(self):
        while self.activa:
            inicio = time.perf_counter()
            codigo = ""
            try:
                solicitud = urllib.request.Request(URL, headers={"Authorization": f"Bearer {self.jwt}"})
                with urllib.request.urlopen(solicitud, timeout=10) as respuesta:
                    estado = respuesta.status
            except urllib.error.HTTPError as error:
                estado = error.code
                try:
                    codigo = json.loads(error.read()).get("codigo", "")
                except ValueError:
                    codigo = "sin cuerpo JSON"
            except OSError as error:
                estado, codigo = 0, type(error).__name__
            self.api = (inicio, estado)
            self.registrar("api", estado_http=estado, codigo=codigo,
                           latencia_ms=f"{(time.perf_counter() - inicio) * 1000:.1f}")
            time.sleep(max(0.0, 0.5 - (time.perf_counter() - inicio)))

    def sondear_contenedor(self):
        while self.activa:
            inicio = time.perf_counter()
            salida = docker("inspect", "-f", "{{.State.Status}}|{{if .State.Health}}{{.State.Health.Status}}{{end}}"
                            "|{{.RestartCount}}", self.contenedor, revisar=False)
            estado, salud, reinicios = (salida.split("|") + ["", "", "0"])[:3]
            self.estado = (inicio, estado, salud, int(reinicios or 0))
            self.registrar("contenedor", estado_contenedor=estado, salud=salud, reinicios=reinicios)
            time.sleep(max(0.0, 0.5 - (time.perf_counter() - inicio)))

    def accion(self, descripcion, funcion):
        self.registrar("accion", detalle=f"inicio: {descripcion}")
        funcion()
        self.registrar("accion", detalle=f"fin: {descripcion}")
        return time.perf_counter()

    def disponible_desde(self, marca):
        return self.api[0] > marca and self.api[1] == 200 and self.estado[0] > marca and self.estado[2] == "healthy"

    def esperar(self, condicion, limite, motivo):
        inicio = time.perf_counter()
        while not condicion():
            if time.perf_counter() - inicio > limite:
                raise SystemExit(f"{self.escenario} r{self.repeticion}: no se cumplió '{motivo}' en {limite} s")
            time.sleep(0.2)


def base_detenida(observacion, args):
    time.sleep(args.previo)
    observacion.accion("docker compose stop bd-evaluaciones", lambda: compose("stop", "bd-evaluaciones"))
    time.sleep(args.caida_bd)
    marca = observacion.accion("docker compose start bd-evaluaciones", lambda: compose("start", "bd-evaluaciones"))
    observacion.esperar(lambda: observacion.disponible_desde(marca), 120, "recuperación")


def proceso_terminado(observacion, args):
    time.sleep(args.previo)
    reinicios = observacion.estado[3]
    observacion.accion("docker exec <contenedor> kill -TERM 1",
                       lambda: docker("exec", observacion.contenedor, "sh", "-c", "kill -TERM 1"))
    observacion.esperar(lambda: observacion.estado[3] > reinicios, 60, "reinicio por la política")
    marca = time.perf_counter()
    observacion.esperar(lambda: observacion.disponible_desde(marca), 120, "recuperación")


def detencion_manual(observacion, args):
    time.sleep(args.previo)
    observacion.accion("docker compose stop evaluaciones", lambda: compose("stop", "evaluaciones"))
    time.sleep(args.detenido)
    marca = observacion.accion("docker compose start evaluaciones", lambda: compose("start", "evaluaciones"))
    observacion.esperar(lambda: observacion.disponible_desde(marca), 120, "recuperación")


ESCENARIOS = {"base_detenida": base_detenida, "proceso_terminado": proceso_terminado,
              "detencion_manual": detencion_manual}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repeticiones", type=int, default=5)
    parser.add_argument("--previo", type=float, default=5, help="Segundos observados antes de provocar la falla.")
    parser.add_argument("--caida-bd", type=float, default=60, help="Segundos que la base permanece detenida.")
    parser.add_argument("--detenido", type=float, default=30, help="Segundos observados tras detener el servicio.")
    parser.add_argument("--salida", type=Path, default=DATOS / "b2_fallas.csv")
    args = parser.parse_args()

    jwt = token()
    compose("up", "-d", "--build", "--wait", "bd-evaluaciones", "evaluaciones", "gateway")
    contenedor = compose("ps", "-q", "evaluaciones")
    archivo, escritor = nuevo_csv(args.salida, COLUMNAS)
    try:
        for repeticion in range(1, args.repeticiones + 1):
            for nombre, escenario in ESCENARIOS.items():
                with Observacion(escritor, nombre, repeticion, contenedor, jwt) as observacion:
                    observacion.esperar(lambda: observacion.disponible_desde(observacion.origen), 120, "estado inicial")
                    escenario(observacion, args)
                    time.sleep(args.previo)
                archivo.flush()
                print(f"{nombre} r{repeticion}: completado", flush=True)
    finally:
        archivo.close()
        compose("down")


if __name__ == "__main__":
    main()
