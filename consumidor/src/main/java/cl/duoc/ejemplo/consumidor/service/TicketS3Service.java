
package cl.duoc.ejemplo.consumidor.service;

import cl.duoc.ejemplo.consumidor.model.Ticket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.core.sync.RequestBody;

import java.io.IOException;

@Service
public class TicketS3Service {

    private static final Logger logger =
            LoggerFactory.getLogger(TicketS3Service.class);

    private final S3Client s3Client;
    private final ObjectMapper objectMapper;

    @Value("${aws.s3.bucket}")
    private String bucket;

    public TicketS3Service(
            S3Client s3Client,
            ObjectMapper objectMapper) {

        this.s3Client = s3Client;
        this.objectMapper = objectMapper;
    }

    public String guardarTicket(Ticket ticket)
            throws IOException {

        String ruta =
                "tickets/ticket-" + ticket.id() + ".json";

        byte[] contenido =
                objectMapper.writeValueAsBytes(ticket);

        PutObjectRequest request =
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(ruta)
                        .contentType("application/json")
                        .ifNoneMatch("*")
                        .build();

        try {

            s3Client.putObject(
                    request,
                    RequestBody.fromBytes(contenido)
            );

            logger.info(
                    "Ticket almacenado en AWS S3: {}",
                    ruta
            );

        } catch (S3Exception e) {

            if (e.statusCode() != 412) {
                throw e;
            }

            // Comprobar si el ticket ya fue almacenado

            GetObjectRequest consulta =
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(ruta)
                            .build();

            byte[] existente =
                    s3Client.getObjectAsBytes(consulta)
                            .asByteArray();

            if (!objectMapper.readTree(contenido)
                    .equals(objectMapper.readTree(existente))) {

                throw new IllegalStateException(
                        "Existe un ticket diferente con el mismo ID",
                        e
                );
            }

            logger.info(
                    "El ticket ya existe en AWS S3: {}",
                    ruta
            );
        }

        return ruta;
    }
}
