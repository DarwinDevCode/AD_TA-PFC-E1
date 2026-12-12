"""Genera las tablas y los gráficos de B1, B2 y B3 a partir de los CSV crudos de data/."""
import argparse
import csv
import statistics
from collections import Counter, defaultdict
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402

RAIZ = Path(__file__).resolve().parent.parent
COLORES = ["#257de0", "#f47230"]
TRAMAS = ["", "//"]

plt.rcParams.update({
    "font.size": 9, "axes.spines.top": False, "axes.spines.right": False,
    "axes.grid": True, "axes.grid.axis": "y", "grid.color": "#e0e0e0", "grid.linewidth": 0.6,
    "axes.axisbelow": True, "axes.edgecolor": "#9c9c9c", "pdf.fonttype": 42,
})


def leer(ruta):
    with ruta.open(encoding="utf-8", newline="") as archivo:
        return list(csv.DictReader(archivo))


def resumen(valores):
    return {"media": statistics.fmean(valores), "de": statistics.stdev(valores) if len(valores) > 1 else 0.0,
            "min": min(valores), "max": max(valores), "n": len(valores)}


def p95(valores):
    return statistics.quantiles(valores, n=100, method="inclusive")[94]


def coma(valor, decimales=2):
    return f"{valor:.{decimales}f}".replace(".", "{,}")


def guardar_csv(ruta, columnas, filas):
    with ruta.open("w", encoding="utf-8", newline="") as archivo:
        escritor = csv.writer(archivo, lineterminator="\n")
        escritor.writerow(columnas)
        escritor.writerows(filas)


def guardar_tex(ruta, encabezado, filas, alineacion):
    lineas = [f"\\begin{{tabular}}{{{alineacion}}}", "\\toprule", " & ".join(encabezado) + " \\\\", "\\midrule"]
    lineas += [" & ".join(fila) + " \\\\" for fila in filas]
    lineas += ["\\bottomrule", "\\end{tabular}", ""]
    ruta.write_text("\n".join(lineas), encoding="utf-8")


def barras_con_repeticiones(eje, grupos, titulo, unidad):
    for posicion, (etiqueta, valores) in enumerate(grupos.items()):
        eje.bar(posicion, statistics.fmean(valores), width=0.6, color=COLORES[posicion], hatch=TRAMAS[posicion],
                edgecolor="white", linewidth=0)
        eje.scatter([posicion] * len(valores), valores, s=14, color="#1f1f1f", zorder=3)
    eje.set_xticks(range(len(grupos)), list(grupos))
    eje.set_title(titulo, fontsize=9)
    eje.set_ylabel(unidad)
    eje.set_ylim(bottom=0)


def analizar_b1(datos, tablas, graficos):
    filas = leer(datos / "b1_imagenes.csv")
    metricas = [("tamano_bytes", "Tamaño de la imagen", "MB", 1e-6),
                ("construccion_sin_cache_s", "Construcción sin caché", "s", 1),
                ("construccion_con_cache_s", "Construcción con caché\n(cambio de una línea)", "s", 1),
                ("arranque_healthy_s", "Arranque hasta healthy", "s", 1),
                ("arranque_spring_s", "Arranque informado por Spring Boot", "s", 1)]
    variantes = ["multietapa", "unaetapa"]
    valores = {(metrica, variante): [float(fila[metrica]) * escala for fila in filas if fila["variante"] == variante]
               for metrica, _, _, escala in metricas for variante in variantes}

    salida_csv, salida_tex = [], []
    for metrica, nombre, unidad, _ in metricas:
        multi, una = (resumen(valores[metrica, variante]) for variante in variantes)
        diferencia = (multi["media"] - una["media"]) / una["media"] * 100
        salida_csv.append([metrica, unidad, multi["n"], f"{multi['media']:.3f}", f"{multi['de']:.3f}",
                           f"{una['media']:.3f}", f"{una['de']:.3f}", f"{diferencia:.1f}"])
        salida_tex.append([f"{nombre.replace(chr(10), ' ')} ({unidad})", f"{coma(multi['media'])} $\\pm$ {coma(multi['de'])}",
                           f"{coma(una['media'])} $\\pm$ {coma(una['de'])}", f"{coma(diferencia, 1)} \\%"])
    guardar_csv(tablas / "b1_resumen.csv", ["metrica", "unidad", "repeticiones", "multietapa_media", "multietapa_de",
                                            "unaetapa_media", "unaetapa_de", "diferencia_pct"], salida_csv)
    guardar_tex(tablas / "b1_resumen.tex", ["Métrica", "Multi-etapa", "Una etapa", "Diferencia"], salida_tex, "lrrr")

    figura, ejes = plt.subplots(1, 4, figsize=(10, 3), layout="constrained")
    for eje, (metrica, nombre, unidad, _) in zip(ejes, metricas[:4]):
        grupos = {"Multi-etapa": valores[metrica, "multietapa"], "Una etapa": valores[metrica, "unaetapa"]}
        barras_con_repeticiones(eje, grupos, nombre, unidad)
    figura.savefig(graficos / "b1_imagenes.pdf", metadata={"CreationDate": None})
    plt.close(figura)


def eventos(filas):
    acciones = [(float(fila["t_s"]), fila["detalle"]) for fila in filas if fila["sonda"] == "accion"]
    return [t for t, detalle in acciones if detalle.startswith("inicio:")]


def primero(filas, desde, condicion):
    for fila in filas:
        if float(fila["t_s"]) > desde and condicion(fila):
            return float(fila["t_s"]) - desde
    return None


def errores_api(filas, desde, hasta):
    return [fila for fila in filas if fila["sonda"] == "api" and desde < float(fila["t_s"]) <= hasta
            and fila["estado_http"] != "200"]


def describir_errores(errores):
    conteo = Counter(f"{fila['estado_http']} {fila['codigo']}".strip() for fila in errores)
    return "; ".join(f"{clave} x{veces}" for clave, veces in conteo.most_common())


def metricas_b2(escenario, filas):
    api = [fila for fila in filas if fila["sonda"] == "api"]
    contenedor = [fila for fila in filas if fila["sonda"] == "contenedor"]
    inicio_falla, *resto = eventos(filas)
    fin_falla = resto[0] if resto else float(filas[-1]["t_s"])
    previos = [int(f["reinicios"]) for f in contenedor if f["reinicios"] and float(f["t_s"]) <= inicio_falla]
    durante = [int(f["reinicios"]) for f in contenedor if f["reinicios"] and inicio_falla < float(f["t_s"]) <= fin_falla]
    no_disponible = primero(api, inicio_falla, lambda fila: fila["estado_http"] != "200")
    resultado = {"primer_error_s": no_disponible, "reinicios": max(durante) - previos[-1]}
    if escenario == "proceso_terminado":
        primer_error = inicio_falla + (no_disponible or 0)
        resultado |= {
            "reinicio_detectado_s": primero(contenedor, inicio_falla,
                                            lambda fila: int(fila["reinicios"] or 0) > previos[-1]),
            "api_recuperada_s": (primero(api, primer_error, lambda fila: fila["estado_http"] == "200") or 0)
            + (no_disponible or 0),
            "errores": describir_errores(errores_api(filas, inicio_falla, float(filas[-1]["t_s"]))),
        }
        reinicio = inicio_falla + resultado["reinicio_detectado_s"]
        resultado["healthy_s"] = primero(contenedor, reinicio, lambda fila: fila["salud"] == "healthy") \
            + resultado["reinicio_detectado_s"]
        return resultado
    restauracion = fin_falla
    errores = errores_api(filas, inicio_falla, restauracion)
    if escenario == "base_detenida":
        resultado["unhealthy_s"] = primero(contenedor, inicio_falla, lambda fila: fila["salud"] == "unhealthy")
    resultado |= {
        "estado_durante_falla": "; ".join(sorted({fila["estado_contenedor"] for fila in contenedor
                                                  if inicio_falla < float(fila["t_s"]) <= restauracion})),
        "latencia_error_ms": statistics.fmean(float(fila["latencia_ms"]) for fila in errores) if errores else None,
        "errores": describir_errores(errores),
        "api_recuperada_s": primero(api, restauracion, lambda fila: fila["estado_http"] == "200"),
        "healthy_s": primero(contenedor, restauracion, lambda fila: fila["salud"] == "healthy"),
    }
    return resultado


NOMBRES_B2 = {
    "primer_error_s": ("Primera respuesta con error tras la falla", "s"),
    "unhealthy_s": ("Paso a unhealthy tras la falla", "s"),
    "latencia_error_ms": ("Latencia de las respuestas con error", "ms"),
    "reinicio_detectado_s": ("Reinicio por la política tras la falla", "s"),
    "healthy_s": ("Vuelta a healthy", "s"),
    "api_recuperada_s": ("Primera respuesta 200", "s"),
    "reinicios": ("Reinicios registrados", ""),
}
TITULOS_B2 = {"base_detenida": "Base de datos detenida", "proceso_terminado": "Proceso Java terminado",
              "detencion_manual": "Detención manual del servicio"}


def analizar_b2(datos, tablas, graficos):
    filas = leer(datos / "b2_fallas.csv")
    grupos = defaultdict(list)
    for fila in filas:
        grupos[fila["escenario"], int(fila["repeticion"])].append(fila)

    for escenario in TITULOS_B2:
        repeticiones = sorted(r for e, r in grupos if e == escenario)
        medidas = [metricas_b2(escenario, grupos[escenario, r]) for r in repeticiones]
        columnas = list(medidas[0])
        guardar_csv(tablas / f"b2_{escenario}.csv", ["repeticion", *columnas],
                    [[r, *(f"{m[c]:.2f}" if isinstance(m[c], float) else m[c] for c in columnas)]
                     for r, m in zip(repeticiones, medidas)])
        salida_tex = []
        for columna in columnas:
            if columna not in NOMBRES_B2:
                continue
            nombre, unidad = NOMBRES_B2[columna]
            valores = [m[columna] for m in medidas if m[columna] is not None]
            s = resumen([float(v) for v in valores])
            etiqueta = f"{nombre} ({unidad})" if unidad else nombre
            salida_tex.append([etiqueta, coma(s["media"]), coma(s["de"]), coma(s["min"]), coma(s["max"])])
        guardar_tex(tablas / f"b2_{escenario}.tex", ["Métrica", "Media", "DE", "Mín.", "Máx."], salida_tex, "lrrrr")

    figura, ejes = plt.subplots(3, 1, figsize=(8, 6.5), layout="constrained")
    for eje, escenario in zip(ejes, TITULOS_B2):
        serie = grupos[escenario, 1]
        cero = eventos(serie)[0]
        no_sano = [(float(f["t_s"]) - cero) for f in serie if f["sonda"] == "contenedor" and f["salud"] != "healthy"]
        for t in no_sano:
            eje.axvspan(t - 0.3, t + 0.3, color="#ececec", linewidth=0)
        api = [f for f in serie if f["sonda"] == "api"]
        eje.scatter([float(f["t_s"]) - cero for f in api], [int(f["estado_http"]) for f in api], s=9,
                    color=COLORES[0], zorder=3)
        for t in eventos(serie):
            eje.axvline(t - cero, color="#1f1f1f", linewidth=0.8, linestyle="--")
        estados = sorted({int(f["estado_http"]) for f in api})
        eje.set_yticks(estados, [str(e) if e else "sin respuesta" for e in estados])
        eje.set_title(f"{TITULOS_B2[escenario]} (repetición 1)", fontsize=9)
        eje.set_ylabel("HTTP")
    ejes[-1].set_xlabel("Tiempo desde la falla (s); líneas: falla y restauración; sombreado: contenedor no healthy")
    figura.savefig(graficos / "b2_linea_tiempo.pdf", metadata={"CreationDate": None})
    plt.close(figura)


def analizar_b3(datos, tablas, graficos):
    filas = leer(datos / "b3_replicas.csv")
    corridas = defaultdict(list)
    for fila in filas:
        corridas[int(fila["replicas"]), int(fila["repeticion"])].append(fila)

    por_corrida, reparto = [], []
    for (replicas, repeticion), solicitudes in sorted(corridas.items()):
        latencias = [float(f["latencia_ms"]) for f in solicitudes]
        duracion = max(float(f["inicio_ms"]) + float(f["latencia_ms"]) for f in solicitudes) / 1000
        errores = sum(f["estado_http"] != "200" for f in solicitudes)
        por_corrida.append([replicas, repeticion, len(solicitudes), statistics.fmean(latencias), p95(latencias),
                            len(solicitudes) / duracion, errores / len(solicitudes) * 100])
        for replica, veces in sorted(Counter(f["replica"] for f in solicitudes).items()):
            reparto.append([replicas, repeticion, replica, veces])
    guardar_csv(tablas / "b3_corridas.csv", ["replicas", "repeticion", "solicitudes", "latencia_media_ms",
                                            "latencia_p95_ms", "solicitudes_por_s", "errores_pct"],
                [[*c[:3], *(f"{v:.3f}" for v in c[3:])] for c in por_corrida])
    guardar_csv(tablas / "b3_reparto.csv", ["replicas", "repeticion", "replica", "solicitudes"], reparto)

    metricas = [(3, "Latencia media", "ms"), (4, "Latencia p95", "ms"), (5, "Rendimiento", "solicitudes/s"),
                (6, "Errores", "%")]
    configuraciones = sorted({c[0] for c in por_corrida})
    valores = {(indice, n): [c[indice] for c in por_corrida if c[0] == n] for indice, *_ in metricas
               for n in configuraciones}
    salida_csv, salida_tex = [], []
    for indice, nombre, unidad in metricas:
        una, tres = (resumen(valores[indice, n]) for n in configuraciones)
        diferencia = (tres["media"] - una["media"]) / una["media"] * 100 if una["media"] else 0.0
        salida_csv.append([nombre, unidad, una["n"], f"{una['media']:.3f}", f"{una['de']:.3f}",
                           f"{tres['media']:.3f}", f"{tres['de']:.3f}", f"{diferencia:.1f}"])
        salida_tex.append([f"{nombre} ({unidad.replace('%', '\\%')})", f"{coma(una['media'])} $\\pm$ {coma(una['de'])}",
                           f"{coma(tres['media'])} $\\pm$ {coma(tres['de'])}", f"{coma(diferencia, 1)} \\%"])
    guardar_csv(tablas / "b3_resumen.csv", ["metrica", "unidad", "repeticiones", "una_media", "una_de",
                                            "tres_media", "tres_de", "diferencia_pct"], salida_csv)
    guardar_tex(tablas / "b3_resumen.tex", ["Métrica", "1 réplica", "3 réplicas", "Diferencia"], salida_tex, "lrrr")

    figura, ejes = plt.subplots(1, 3, figsize=(9, 2.8), layout="constrained")
    for eje, (indice, nombre, unidad) in zip(ejes, metricas[:3]):
        grupos = {f"{n} réplica{'s' if n > 1 else ''}": valores[indice, n] for n in configuraciones}
        barras_con_repeticiones(eje, grupos, nombre, unidad)
    figura.savefig(graficos / "b3_replicas.pdf", metadata={"CreationDate": None})
    plt.close(figura)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--datos", type=Path, default=RAIZ / "data")
    parser.add_argument("--salida", type=Path, default=RAIZ / "analysis")
    args = parser.parse_args()
    tablas, graficos = args.salida / "tablas", args.salida / "graficos"
    tablas.mkdir(parents=True, exist_ok=True)
    graficos.mkdir(parents=True, exist_ok=True)
    for analizar, archivo in ((analizar_b1, "b1_imagenes.csv"), (analizar_b2, "b2_fallas.csv"),
                              (analizar_b3, "b3_replicas.csv")):
        if (args.datos / archivo).exists():
            analizar(args.datos, tablas, graficos)
            print(f"Analizado {archivo}")


if __name__ == "__main__":
    main()
