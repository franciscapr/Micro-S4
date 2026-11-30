package cl.duoc.ejemplo.microservicio.model;

import java.math.BigDecimal;

public record EstadisticasEvento(
    String eventoId,
    long totalTickets,
    long ticketsReservados,
    long ticketsVendidos,
    long ticketsCancelados,
    long entradasReservadas,
    long entradasVendidas,
    BigDecimal ingresosVentas,
    BigDecimal montoReservado
) {}
