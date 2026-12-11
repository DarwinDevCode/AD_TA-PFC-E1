import csv
import os
import subprocess
from pathlib import Path

from generar_token import DOCENTE_SINTETICO, emitir, leer_env

RAIZ = Path(__file__).resolve().parent.parent
DATOS = RAIZ / "data"
PROYECTO = "ga-pe-u2-exp"
PUERTO = "18080"
SOLICITUD = "4c21d58c-28f1-46c5-a0d5-9147a9f44c71"


def configuracion():
    valores = leer_env(RAIZ / ".env")
    if not valores:
        raise SystemExit("Crea el archivo .env a partir de .env.example antes de ejecutar los experimentos.")
    return valores


def docker(*argumentos, revisar=True):
    resultado = subprocess.run(["docker", *argumentos], capture_output=True, text=True, encoding="utf-8")
    if revisar and resultado.returncode != 0:
        raise SystemExit(f"Falló docker {' '.join(argumentos[:3])}: {resultado.stderr.strip()}")
    return resultado.stdout.strip()


def compose(*argumentos):
    comando = ["compose", "-p", PROYECTO, "-f", str(RAIZ / "docker-compose.yml"), *argumentos]
    resultado = subprocess.run(["docker", *comando], capture_output=True, text=True, encoding="utf-8",
                               env=os.environ | {"GATEWAY_PUERTO": PUERTO})
    if resultado.returncode != 0:
        raise SystemExit(f"Falló docker compose {' '.join(argumentos)}: {resultado.stderr.strip()}")
    return resultado.stdout.strip()


def token(minutos=180):
    valores = configuracion()
    return emitir(valores["JWT_SECRETO"], valores["JWT_EMISOR"], DOCENTE_SINTETICO, minutos)


def nuevo_csv(ruta, columnas):
    if ruta.exists():
        raise SystemExit(f"{ruta} ya existe: los datos crudos no se sobrescriben. Usa --salida con otra ruta.")
    ruta.parent.mkdir(parents=True, exist_ok=True)
    archivo = ruta.open("w", newline="", encoding="utf-8")
    escritor = csv.writer(archivo, lineterminator="\n")
    escritor.writerow(columnas)
    return archivo, escritor
