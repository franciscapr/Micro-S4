
package cl.duoc.ejemplo.consumidor.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Ticket(

        String id,
        String usuarioId,
        String eventoId,
        Integer cantidadEntradas,
        BigDecimal precioUnitario,
        BigDecimal total,
        Estado estado,
        Instant fechaCreacion

) {

    public enum Estado {

        RESERVADO,
        VENDIDO,
        CANCELADO
    }
}
