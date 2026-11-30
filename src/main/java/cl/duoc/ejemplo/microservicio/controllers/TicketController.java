package cl.duoc.ejemplo.microservicio.controllers;

import cl.duoc.ejemplo.microservicio.model.Ticket;
import cl.duoc.ejemplo.microservicio.service.TicketS3Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.Map;
import java.util.List;
import java.util.Arrays;
import java.io.IOException;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private final TicketS3Service ticketS3Service;
    private final ObjectMapper objectMapper;

    public TicketController(
            TicketS3Service ticketS3Service,
            ObjectMapper objectMapper) {

        this.ticketS3Service = ticketS3Service;
        this.objectMapper = objectMapper;
    }


    // DATOS PARA GENERAR TICKET

    public record SolicitudTicket(

            String eventoId,
            Integer cantidadEntradas,
            BigDecimal precioUnitario

    ) {}


    // DATOS PARA MODIFICAR TICKET

    public record SolicitudModificacion(

            Integer cantidadEntradas,
            Ticket.Estado estado

    ) {}


    // ==========================================
    // ENDPOINT 1: GENERAR TICKET
    // ==========================================

    @PostMapping("/generar")
    public ResponseEntity<Ticket> generarTicket(

            @RequestBody SolicitudTicket solicitud,
            @AuthenticationPrincipal Jwt jwt

    ) {

        validarDatos(
                solicitud.eventoId(),
                solicitud.cantidadEntradas(),
                solicitud.precioUnitario()
        );

        String usuarioId = obtenerUsuarioId(jwt);

        String id = UUID.randomUUID().toString();

        BigDecimal total = solicitud.precioUnitario()
                .multiply(BigDecimal.valueOf(
                        solicitud.cantidadEntradas()
                ));

        Ticket ticket = new Ticket(

                id,
                usuarioId,
                solicitud.eventoId(),
                solicitud.cantidadEntradas(),
                solicitud.precioUnitario(),
                total,
                Ticket.Estado.RESERVADO,
                Instant.now()

        );

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(
                                        "ticket-" + id + ".json"
                                )
                                .build()
                                .toString()
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(ticket);
    }


    // ==========================================
    // ENDPOINT 2: SUBIR TICKET A AWS S3
    // ==========================================

    @PostMapping(
            value = "/{id}/archivo",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<Map<String, String>> subirTicket(

            @PathVariable String id,
            @RequestParam("archivo") MultipartFile archivo,
            @AuthenticationPrincipal Jwt jwt

    ) {

        String usuarioId = obtenerUsuarioId(jwt);

        validarId(id);

        if (archivo.isEmpty()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo esta vacio"
            );
        }

        if (archivo.getSize() > 65536) {

            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "El archivo supera el limite permitido"
            );
        }

        String nombreEsperado =
                "ticket-" + id + ".json";

        if (!nombreEsperado.equals(
                archivo.getOriginalFilename())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El nombre del archivo debe ser "
                            + nombreEsperado
            );
        }

        Ticket ticket;

        try {

            ticket = objectMapper.readValue(
                    archivo.getInputStream(),
                    Ticket.class
            );

        } catch (IOException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo no contiene un ticket JSON valido",
                    e
            );
        }

        if (ticket == null || !id.equals(ticket.id())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El identificador del ticket no coincide"
            );
        }

        if (!usuarioId.equals(ticket.usuarioId())) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "El ticket pertenece a otro usuario"
            );
        }

        validarDatos(
                ticket.eventoId(),
                ticket.cantidadEntradas(),
                ticket.precioUnitario()
        );

        BigDecimal totalCalculado =
                ticket.precioUnitario()
                        .multiply(BigDecimal.valueOf(
                                ticket.cantidadEntradas()
                        ));

        if (ticket.total() == null
                || totalCalculado.compareTo(
                        ticket.total()) != 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El total del ticket es incorrecto"
            );
        }

        if (ticket.estado() != Ticket.Estado.RESERVADO) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Un ticket nuevo debe estar RESERVADO"
            );
        }

        Ticket ticketSeguro = new Ticket(

                id,
                usuarioId,
                ticket.eventoId(),
                ticket.cantidadEntradas(),
                ticket.precioUnitario(),
                totalCalculado,
                Ticket.Estado.RESERVADO,
                Instant.now()

        );

        String ruta =
                ticketS3Service.guardarTicket(ticketSeguro);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(Map.of(

                        "mensaje",
                        "Ticket almacenado correctamente",

                        "id",
                        id,

                        "ruta",
                        ruta

                ));
    }


    // ==========================================
    // ENDPOINT 3: DESCARGAR TICKETS POR USUARIO
    // ==========================================

    @GetMapping("/usuario/{usuarioId}")
    public ResponseEntity<List<Ticket>> descargarPorUsuario(

            @PathVariable String usuarioId,
            @AuthenticationPrincipal Jwt jwt

    ) {

        String usuarioAutenticado = obtenerUsuarioId(jwt);

        if (!usuarioAutenticado.equals(usuarioId)
                && !esAdministrador(jwt)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permiso para consultar estos tickets"
            );
        }

        List<Ticket> tickets =
                ticketS3Service.listarPorUsuario(usuarioId);

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"tickets-usuario.json\""
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(tickets);
    }


    // ==========================================
    // ENDPOINT 4: DESCARGAR TICKETS POR EVENTO
    // ==========================================

    @GetMapping("/evento/{eventoId}")
    public ResponseEntity<List<Ticket>> descargarPorEvento(

            @PathVariable String eventoId,
            @AuthenticationPrincipal Jwt jwt

    ) {

        String usuarioAutenticado = obtenerUsuarioId(jwt);

        List<Ticket> tickets =
                ticketS3Service.listarPorEvento(eventoId);

        if (!esAdministrador(jwt)) {

            tickets = tickets.stream()
                    .filter(ticket ->
                            usuarioAutenticado.equals(
                                    ticket.usuarioId()))
                    .toList();
        }

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"tickets-evento.json\""
                )
                .contentType(MediaType.APPLICATION_JSON)
                .body(tickets);
    }


    // ==========================================
    // ENDPOINT 5: MODIFICAR TICKET
    // ==========================================

    @PutMapping("/{id}")
    public ResponseEntity<Ticket> modificarTicket(

            @PathVariable String id,
            @RequestBody SolicitudModificacion solicitud,
            @AuthenticationPrincipal Jwt jwt

    ) {

        validarId(id);

        obtenerUsuarioId(jwt);

        // Recuperar ticket existente

        Ticket ticketOriginal =
                ticketS3Service.obtenerTicket(id);

        // Comprobar propietario o administrador

        validarPermiso(ticketOriginal, jwt);

        // Solamente se modifican tickets reservados

        if (ticketOriginal.estado()
                != Ticket.Estado.RESERVADO) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden modificar tickets reservados"
            );
        }

        if (solicitud.cantidadEntradas() == null
                && solicitud.estado() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No se proporcionaron modificaciones"
            );
        }

        // Mantener cantidad si no se proporciona otra

        Integer cantidad = solicitud.cantidadEntradas() != null
                ? solicitud.cantidadEntradas()
                : ticketOriginal.cantidadEntradas();

        // Mantener estado si no se proporciona otro

        Ticket.Estado nuevoEstado = solicitud.estado() != null
                ? solicitud.estado()
                : ticketOriginal.estado();

        // Solamente un administrador confirma ventas

        if (nuevoEstado == Ticket.Estado.VENDIDO
                && !esAdministrador(jwt)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Solo un administrador puede confirmar ventas"
            );
        }

        // Validar datos actualizados

        validarDatos(
                ticketOriginal.eventoId(),
                cantidad,
                ticketOriginal.precioUnitario()
        );

        // Recalcular el importe total

        BigDecimal nuevoTotal =
                ticketOriginal.precioUnitario()
                        .multiply(BigDecimal.valueOf(cantidad));

        // Mantener los datos que no pueden modificarse

        Ticket ticketActualizado = new Ticket(

                ticketOriginal.id(),
                ticketOriginal.usuarioId(),
                ticketOriginal.eventoId(),
                cantidad,
                ticketOriginal.precioUnitario(),
                nuevoTotal,
                nuevoEstado,
                ticketOriginal.fechaCreacion()

        );

        ticketS3Service.actualizarTicket(ticketActualizado);

        return ResponseEntity.ok(ticketActualizado);
    }


    // ==========================================
    // ENDPOINT 6: ELIMINAR TICKET
    // ==========================================

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarTicket(

            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt

    ) {

        validarId(id);

        obtenerUsuarioId(jwt);

        // Recuperar ticket antes de eliminarlo

        Ticket ticket =
                ticketS3Service.obtenerTicket(id);

        // Comprobar permisos sobre el recurso

        validarPermiso(ticket, jwt);

        // Proteger el historial de ventas

        if (ticket.estado() == Ticket.Estado.VENDIDO) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No se puede eliminar un ticket vendido"
            );
        }

        ticketS3Service.eliminarTicket(id);

        return ResponseEntity.noContent().build();
    }


    // ==========================================
    // METODOS PRIVADOS DE VALIDACION Y SEGURIDAD
    // ==========================================

    private void validarDatos(
            String eventoId,
            Integer cantidadEntradas,
            BigDecimal precioUnitario) {

        if (eventoId == null
                || eventoId.isBlank()
                || cantidadEntradas == null
                || cantidadEntradas <= 0
                || precioUnitario == null
                || precioUnitario.signum() < 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Datos del ticket invalidos"
            );
        }
    }


    private String obtenerUsuarioId(Jwt jwt) {

        if (jwt == null
                || jwt.getSubject() == null
                || jwt.getSubject().isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Usuario no autenticado"
            );
        }

        return jwt.getSubject();
    }


    private void validarId(String id) {

        try {

            if (!UUID.fromString(id)
                    .toString()
                    .equals(id)) {

                throw new IllegalArgumentException();
            }

        } catch (IllegalArgumentException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Identificador de ticket invalido"
            );
        }
    }


    // ==========================================
    // VALIDAR PERMISO ADMINISTRATIVO AZURE AD B2C
    // ==========================================

    private boolean esAdministrador(Jwt jwt) {

        if (jwt == null) {

            return false;
        }

        String permisos = jwt.getClaimAsString("scp");

        String cliente = jwt.getClaimAsString("azp");

        return "d52ac8b2-ce58-48df-be35-2d44a273291e"
                .equals(cliente)

                && permisos != null

                && Arrays.asList(permisos.split("\\s+"))
                        .contains("Tickets.Admin");
    }


    // COMPROBAR AUTORIZACION SOBRE EL TICKET

    private void validarPermiso(Ticket ticket, Jwt jwt) {

        String usuarioId = obtenerUsuarioId(jwt);

        if (!usuarioId.equals(ticket.usuarioId())
                && !esAdministrador(jwt)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permiso sobre este ticket"
            );
        }
    }
}