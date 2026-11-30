
package cl.duoc.ejemplo.microservicio.service;

import cl.duoc.ejemplo.microservicio.model.Ticket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.JsonProcessingException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.core.exception.SdkException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class TicketS3Service {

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

    // CONSTRUIR RUTA DEL TICKET

    private String obtenerRuta(String id) {

        return "tickets/ticket-" + id + ".json";
    }


    // GUARDAR TICKET NUEVO

    public String guardarTicket(Ticket ticket) {

        return escribirTicket(ticket, true);
    }


    // ACTUALIZAR TICKET EXISTENTE

    public String actualizarTicket(Ticket ticket) {

        return escribirTicket(ticket, false);
    }


    // ESCRIBIR ARCHIVO JSON EN AWS S3

    private String escribirTicket(
            Ticket ticket,
            boolean nuevo) {

        String ruta = obtenerRuta(ticket.id());

        try {

            byte[] contenido =
                    objectMapper.writeValueAsBytes(ticket);

            PutObjectRequest.Builder builder =
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(ruta)
                            .contentType("application/json");

            // Impedir sobrescribir un ticket nuevo

            if (nuevo) {
                builder.ifNoneMatch("*");
            }

            s3Client.putObject(
                    builder.build(),
                    RequestBody.fromBytes(contenido)
            );

            return ruta;

        } catch (JsonProcessingException e) {

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo convertir el ticket a JSON",
                    e
            );

        } catch (S3Exception e) {

            if (e.statusCode() == 412
                    || e.statusCode() == 409) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Conflicto al guardar el ticket",
                        e
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Error al guardar el ticket en AWS S3",
                    e
            );

        } catch (SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo conectar con AWS S3",
                    e
            );
        }
    }


    // OBTENER TICKET POR ID

    public Ticket obtenerTicket(String id) {

        try {

            GetObjectRequest request =
                    GetObjectRequest.builder()
                            .bucket(bucket)
                            .key(obtenerRuta(id))
                            .build();

            byte[] contenido =
                    s3Client.getObjectAsBytes(request)
                            .asByteArray();

            Ticket ticket = objectMapper.readValue(
                    contenido,
                    Ticket.class
            );

            if (ticket == null || !id.equals(ticket.id())) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY,
                        "Ticket almacenado invalido"
                );
            }

            return ticket;

        } catch (S3Exception e) {

            if (e.statusCode() == 404) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "El ticket no existe",
                        e
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Error al recuperar el ticket desde S3",
                    e
            );

        } catch (IOException | SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo recuperar el ticket",
                    e
            );
        }
    }


    // RECUPERAR TODOS LOS TICKETS

    public List<Ticket> listarTickets() {

        List<Ticket> tickets = new ArrayList<>();

        try {

            ListObjectsV2Request request =
                    ListObjectsV2Request.builder()
                            .bucket(bucket)
                            .prefix("tickets/")
                            .build();

            for (ListObjectsV2Response pagina :
                    s3Client.listObjectsV2Paginator(request)) {

                for (S3Object objeto : pagina.contents()) {

                    if (!objeto.key().endsWith(".json")) {

                        continue;
                    }

                    GetObjectRequest getRequest =
                            GetObjectRequest.builder()
                                    .bucket(bucket)
                                    .key(objeto.key())
                                    .build();

                    byte[] contenido =
                            s3Client.getObjectAsBytes(getRequest)
                                    .asByteArray();

                    Ticket ticket = objectMapper.readValue(
                            contenido,
                            Ticket.class
                    );

                    if (ticket != null) {

                        tickets.add(ticket);
                    }
                }
            }

            return tickets;

        } catch (IOException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo interpretar un ticket almacenado",
                    e
            );

        } catch (SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudieron recuperar los tickets",
                    e
            );
        }
    }


    // LISTAR TICKETS POR USUARIO

    public List<Ticket> listarPorUsuario(String usuarioId) {

        return listarTickets()
                .stream()
                .filter(ticket ->
                        usuarioId.equals(ticket.usuarioId()))
                .toList();
    }


    // LISTAR TICKETS POR EVENTO

    public List<Ticket> listarPorEvento(String eventoId) {

        return listarTickets()
                .stream()
                .filter(ticket ->
                        eventoId.equals(ticket.eventoId()))
                .toList();
    }


    // ELIMINAR TICKET DE AWS S3

    public void eliminarTicket(String id) {

        try {

            DeleteObjectRequest request =
                    DeleteObjectRequest.builder()
                            .bucket(bucket)
                            .key(obtenerRuta(id))
                            .build();

            s3Client.deleteObject(request);

        } catch (SdkException e) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "No se pudo eliminar el ticket desde S3",
                    e
            );
        }
    }
}
