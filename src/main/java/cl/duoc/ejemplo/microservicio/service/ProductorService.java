
package cl.duoc.ejemplo.microservicio.service;

import cl.duoc.ejemplo.microservicio.config.RabbitMQConfig;
import cl.duoc.ejemplo.microservicio.model.Ticket;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.TimeUnit;

@Service
public class ProductorService {

    private static final Logger logger =
            LoggerFactory.getLogger(ProductorService.class);

    private final RabbitTemplate rabbitTemplate;

    public ProductorService(RabbitTemplate rabbitTemplate) {

        this.rabbitTemplate = rabbitTemplate;
        this.rabbitTemplate.setMandatory(true);
    }

    public void enviarTicket(Ticket ticket) {

        CorrelationData correlation = new CorrelationData();

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.MAIN_EXCHANGE,
                "",
                ticket,
                correlation
        );

        try {

            var confirmacion = correlation.getFuture()
                    .get(10, TimeUnit.SECONDS);

            if (!confirmacion.isAck()
                    || correlation.getReturned() != null) {

                throw new AmqpException(
                    "RabbitMQ no pudo entregar el mensaje"
                );
            }

            logger.info(
                "Ticket confirmado por RabbitMQ. ID: {}",
                ticket.id()
            );

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            throw new AmqpException(
                "Publicacion interrumpida", e
            );

        } catch (Exception e) {

            throw new AmqpException(
                "No se pudo confirmar la publicacion", e
            );
        }
    }
}
