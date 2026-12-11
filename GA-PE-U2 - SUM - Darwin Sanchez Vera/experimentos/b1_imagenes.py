"""B1: compara la imagen multi-etapa con una de una sola etapa."""
import argparse
import re
import shutil
import tempfile
import time
from datetime import datetime, timezone
from pathlib import Path

from comun import DATOS, PROYECTO, RAIZ, compose, configuracion, docker, nuevo_csv

DOCKERFILES = {
    "multietapa": RAIZ / "src" / "Dockerfile",
    "unaetapa": RAIZ / "experimentos" / "Dockerfile.unaetapa",
}
CLASE_PRINCIPAL = Path("main/java/ec/edu/uteq/bccp/evaluaciones/EvaluacionesApplication.java")
COLUMNAS = ["fecha", "variante", "repeticion", "tamano_bytes", "construccion_sin_cache_s",
            "construccion_con_cache_s", "arranque_healthy_s", "arranque_spring_s"]


def construir(dockerfile, contexto, etiqueta, sin_cache):
    inicio = time.perf_counter()
    docker("build", "-q", *(["--no-cache"] if sin_cache else []), "-f", str(dockerfile), "-t", etiqueta, str(contexto))
    return time.perf_counter() - inicio


def arrancar(etiqueta, valores):
    variables = {"BD_HOST": "bd-evaluaciones"} | {
        clave: valores[clave] for clave in ("BD_NOMBRE", "BD_USUARIO", "BD_CLAVE", "JWT_EMISOR", "JWT_SECRETO")}
    opciones = [opcion for clave, valor in variables.items() for opcion in ("-e", f"{clave}={valor}")]
    inicio = time.perf_counter()
    contenedor = docker("run", "-d", "--network", f"{PROYECTO}_datos", *opciones, etiqueta)
    try:
        while (salud := docker("inspect", "-f", "{{.State.Health.Status}}", contenedor)) != "healthy":
            if salud == "unhealthy" or time.perf_counter() - inicio > 120:
                raise SystemExit(f"{etiqueta} no llegó a healthy: {docker('logs', contenedor)[-2000:]}")
            time.sleep(0.2)
        healthy = time.perf_counter() - inicio
        spring = re.search(r"Started \w+ in ([\d.]+) seconds", docker("logs", contenedor))
        return healthy, float(spring.group(1))
    finally:
        docker("rm", "-f", contenedor)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repeticiones", type=int, default=5)
    parser.add_argument("--salida", type=Path, default=DATOS / "b1_imagenes.csv")
    args = parser.parse_args()

    valores = configuracion()
    compose("up", "-d", "--build", "--wait", "bd-evaluaciones", "evaluaciones")
    compose("rm", "-sf", "evaluaciones")
    archivo, escritor = nuevo_csv(args.salida, COLUMNAS)
    temporal = Path(tempfile.mkdtemp(prefix="b1-"))
    try:
        for repeticion in range(1, args.repeticiones + 1):
            orden = list(DOCKERFILES) if repeticion % 2 else list(reversed(DOCKERFILES))
            for variante in orden:
                contexto = temporal / f"{variante}-{repeticion}"
                shutil.copytree(RAIZ / "src", contexto, ignore=shutil.ignore_patterns("target"))
                etiqueta = f"ga-pe-u2-b1:{variante}"
                sin_cache = construir(DOCKERFILES[variante], contexto, etiqueta, True)
                with (contexto / CLASE_PRINCIPAL).open("a", encoding="utf-8") as clase:
                    clase.write(f"// B1 {variante} {repeticion} {time.time_ns()}\n")
                con_cache = construir(DOCKERFILES[variante], contexto, etiqueta, False)
                tamano = docker("image", "inspect", "-f", "{{.Size}}", etiqueta)
                healthy, spring = arrancar(etiqueta, valores)
                docker("image", "rm", etiqueta)
                fecha = datetime.now(timezone.utc).isoformat(timespec="seconds")
                escritor.writerow([fecha, variante, repeticion, tamano, f"{sin_cache:.2f}",
                                   f"{con_cache:.2f}", f"{healthy:.2f}", f"{spring:.3f}"])
                archivo.flush()
                print(f"{variante} r{repeticion}: {int(tamano) / 1e6:.0f} MB, sin caché {sin_cache:.1f} s, "
                      f"con caché {con_cache:.1f} s, healthy {healthy:.1f} s", flush=True)
    finally:
        archivo.close()
        shutil.rmtree(temporal, ignore_errors=True)
        compose("down")


if __name__ == "__main__":
    main()
