package ec.edu.uteq.sgac.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("sgac.limites")
record LimitesProperties(Cuota usuario, Cuota autenticacion) {
    record Cuota(int capacidad, int porMinuto) {
    }
}
