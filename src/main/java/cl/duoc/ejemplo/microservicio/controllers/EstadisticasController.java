package cl.duoc.ejemplo.microservicio.controllers;

import cl.duoc.ejemplo.microservicio.model.Ticket;
import cl.duoc.ejemplo.microservicio.model.EstadisticasEvento;
import cl.duoc.ejemplo.microservicio.service.TicketS3Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Arrays;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/tickets/estadisticas")
public class EstadisticasController {

    private final TicketS3Service ticketS3Service;

    public EstadisticasController(
            TicketS3Service ticketS3Service) {

        this.ticketS3Service = ticketS3Service;
    }


    // ENDPOINT: ESTADISTICAS DE VENTAS Y RESERVAS

    @GetMapping("/{eventoId}")
    public ResponseEntity<EstadisticasEvento>
            obtenerEstadisticas(

                    @PathVariable String eventoId,
                    @AuthenticationPrincipal Jwt jwt

    ) {

        // Comprobar autenticacion

        if (jwt == null
                || jwt.getSubject() == null
                || jwt.getSubject().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Usuario no autenticado"
            );
        }

        // Comprobar autorizacion administrativa

        if (!esAdministrador(jwt)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permiso para consultar estadisticas"
            );
        }

        // Validar identificador del evento

        if (eventoId == null || eventoId.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Identificador de evento invalido"
            );
        }

        // Recuperar tickets almacenados en AWS S3

        List<Ticket> tickets =
                ticketS3Service.listarPorEvento(eventoId);


        // CONTABILIZAR TICKETS

        long totalTickets = tickets.size();

        long ticketsReservados = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.RESERVADO)
                .count();

        long ticketsVendidos = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.VENDIDO)
                .count();

        long ticketsCancelados = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.CANCELADO)
                .count();


        // CONTABILIZAR ENTRADAS

        long entradasReservadas = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.RESERVADO)
                .mapToLong(Ticket::cantidadEntradas)
                .sum();

        long entradasVendidas = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.VENDIDO)
                .mapToLong(Ticket::cantidadEntradas)
                .sum();


        // CALCULAR INGRESOS POR VENTAS

        BigDecimal ingresosVentas = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.VENDIDO)
                .map(Ticket::total)
                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                );


        // CALCULAR MONTO DE RESERVAS PENDIENTES

        BigDecimal montoReservado = tickets.stream()
                .filter(ticket ->
                        ticket.estado()
                                == Ticket.Estado.RESERVADO)
                .map(Ticket::total)
                .reduce(
                        BigDecimal.ZERO,
                        BigDecimal::add
                );


        // CONSTRUIR REPORTE DEL EVENTO

        EstadisticasEvento estadisticas =
                new EstadisticasEvento(

                        eventoId,

                        totalTickets,
                        ticketsReservados,
                        ticketsVendidos,
                        ticketsCancelados,

                        entradasReservadas,
                        entradasVendidas,
                        ingresosVentas,
                        montoReservado

                );

        return ResponseEntity.ok(estadisticas);
    }


    // VALIDAR PERMISO ADMINISTRATIVO DESDE JWT DE AZURE B2C

    private boolean esAdministrador(Jwt jwt) {

        String permisos = jwt.getClaimAsString("scp");

        String cliente = jwt.getClaimAsString("azp");

        return "d52ac8b2-ce58-48df-be35-2d44a273291e"
                .equals(cliente)

                && permisos != null

                && Arrays.asList(permisos.split("\\s+"))
                        .contains("Tickets.Admin");
    }
}