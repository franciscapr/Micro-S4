
package cl.duoc.ejemplo.consumidor.service;

import cl.duoc.ejemplo.consumidor.model.Ticket;

import java.time.ZoneOffset;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class TicketOracleService {

    private static final Logger logger =
            LoggerFactory.getLogger(TicketOracleService.class);

    private final JdbcTemplate jdbcTemplate;

    public TicketOracleService(JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    public void guardarTicket(Ticket ticket) {

        String sql = """
                MERGE INTO ADMIN.TICKETS_RABBITMQ destino
                USING (
                    SELECT ? AS ID FROM DUAL
                ) origen
                ON (destino.ID = origen.ID)

                WHEN NOT MATCHED THEN

                INSERT (
                    ID,
                    USUARIO_ID,
                    EVENTO_ID,
                    CANTIDAD_ENTRADAS,
                    PRECIO_UNITARIO,
                    TOTAL,
                    ESTADO,
                    FECHA_CREACION
                )

                VALUES (
                    origen.ID, ?, ?, ?, ?, ?, ?, ?
                )
                """;

        int filas = jdbcTemplate.update(

                sql,

                ticket.id(),
                ticket.usuarioId(),
                ticket.eventoId(),
                ticket.cantidadEntradas(),
                ticket.precioUnitario(),
                ticket.total(),
                ticket.estado().name(),
                ticket.fechaCreacion().atOffset(ZoneOffset.UTC)

        );

        if (filas > 0) {

            logger.info(
                    "Ticket almacenado en Oracle Cloud. ID: {}",
                    ticket.id()
            );

        } else {

            logger.info(
                    "El ticket ya existe en Oracle Cloud. ID: {}",
                    ticket.id()
            );
        }
    }
}
