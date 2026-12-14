
package cl.duoc.ejemplo.consumidor.service;

import cl.duoc.ejemplo.consumidor.config.RabbitMQConfig;
import cl.duoc.ejemplo.consumidor.model.Ticket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.UUID;

@Service
public class ConsumidorService {

    private static final Logger logger =
            LoggerFactory.getLogger(ConsumidorService.class);

    private final ObjectMapper objectMapper;
    private final TicketOracleService ticketOracleService;
    private final TicketS3Service ticketS3Service;

    public ConsumidorService(
            ObjectMapper objectMapper,
            TicketOracleService ticketOracleService,
            TicketS3Service ticketS3Service) {

        this.objectMapper = objectMapper;
        this.ticketOracleService = ticketOracleService;
        this.ticketS3Service = ticketS3Service;
    }

    @RabbitListener(
            id = "listener-myQueue",
            queues = RabbitMQConfig.MAIN_QUEUE,
            ackMode = "MANUAL"
    )
    public void recibirMensaje(
            Message message,
            Channel channel) throws IOException {

        long deliveryTag =
                message.getMessageProperties()
                        .getDeliveryTag();

        try {

            // Convertir el mensaje JSON a un ticket

            Ticket ticket = objectMapper.readValue(
                    message.getBody(),
                    Ticket.class
            );

            logger.info(
                    "Mensaje recibido desde RabbitMQ"
            );

            // Validar los datos recibidos

            validarTicket(ticket);

            // Almacenar datos en Oracle Cloud

            ticketOracleService.guardarTicket(ticket);

            // Generar y almacenar archivo en AWS S3

            String ruta =
                    ticketS3Service.guardarTicket(ticket);

            logger.info(
                    "Ticket procesado correctamente. ID: {}",
                    ticket.id()
            );

            logger.info(
                    "Archivo generado en S3: {}",
                    ruta
            );

        } catch (Exception e) {

            logger.error(
                    "Error al procesar el mensaje",
                    e
            );

            // Rechazar mensaje y enviarlo a la DLQ

            channel.basicNack(
                    deliveryTag,
                    false,
                    false
            );

            return;
        }

        // Confirmar el mensaje procesado correctamente

        channel.basicAck(
                deliveryTag,
                false
        );

        logger.info(
                "Mensaje confirmado mediante ACK"
        );
    }


    // VALIDACION DE LOS DATOS DEL TICKET

    private void validarTicket(Ticket ticket) {

        if (ticket == null
                || ticket.id() == null
                || ticket.usuarioId() == null
                || ticket.usuarioId().isBlank()
                || ticket.eventoId() == null
                || ticket.eventoId().isBlank()
                || ticket.cantidadEntradas() == null
                || ticket.cantidadEntradas() <= 0
                || ticket.precioUnitario() == null
                || ticket.precioUnitario().signum() < 0
                || ticket.total() == null
                || ticket.estado() != Ticket.Estado.RESERVADO
                || ticket.fechaCreacion() == null) {

            throw new IllegalArgumentException(
                    "Los datos del ticket son invalidos"
            );
        }

        // Validar identificador UUID

        if (!UUID.fromString(ticket.id())
                .toString().equals(ticket.id())) {

            throw new IllegalArgumentException(
                    "Identificador del ticket invalido"
            );
        }

        // Validar total del ticket

        BigDecimal totalCalculado =
                ticket.precioUnitario()
                        .multiply(
                                BigDecimal.valueOf(
                                        ticket.cantidadEntradas()
                                )
                        );

        if (totalCalculado.compareTo(ticket.total()) != 0) {

            throw new IllegalArgumentException(
                    "El total del ticket es incorrecto"
            );
        }
    }
}
