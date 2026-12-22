package com.tiqueo.compartido.error;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Traduce excepciones a respuestas RFC 9457 con {@code codigo} estable (04_ARQUITECTURA §3.4).
 * Los errores inesperados se registran con una referencia y el usuario no ve detalles técnicos.
 */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(ErrorNegocio.class)
    ProblemDetail negocio(ErrorNegocio error) {
        ProblemDetail problema = problema(error.estado(), error.codigo(), error.getMessage());
        error.datos().forEach(problema::setProperty);
        return problema;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacion(MethodArgumentNotValidException error) {
        List<Map<String, String>> errores = error.getBindingResult().getFieldErrors().stream()
            .map(campo -> Map.of("campo", campo.getField(),
                                 "mensaje", String.valueOf(campo.getDefaultMessage())))
            .toList();
        ProblemDetail problema = problema(HttpStatus.BAD_REQUEST, "VALIDACION", "Revise los datos ingresados.");
        problema.setProperty("errores", errores);
        return problema;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail ilegible(HttpMessageNotReadableException error) {
        return problema(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "La solicitud no tiene un formato válido.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail archivoGrande(MaxUploadSizeExceededException error) {
        return problema(HttpStatus.CONTENT_TOO_LARGE, "ARCHIVO_GRANDE", "El archivo supera el máximo de 10 MB.");
    }

    /** Parámetro con un valor no admitido (por ejemplo, un filtro o un identificador mal escrito). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail parametroInvalido(MethodArgumentTypeMismatchException error) {
        return problema(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA",
            "El valor de \"" + error.getName() + "\" no es válido.");
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail conflicto(ObjectOptimisticLockingFailureException error) {
        return problema(HttpStatus.CONFLICT, "CONFLICTO_EDICION",
            "Otro usuario modificó este registro; recargue.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail prohibido(AccessDeniedException error) {
        return problema(HttpStatus.FORBIDDEN, "SIN_PERMISO", "No tiene permiso para realizar esta acción.");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ProblemDetail metodo(HttpRequestMethodNotSupportedException error) {
        return problema(HttpStatus.METHOD_NOT_ALLOWED, "METODO_NO_PERMITIDO", "Operación no disponible.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail noEncontrado(NoResourceFoundException error) {
        return problema(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", "El recurso solicitado no existe.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail inesperado(Exception error) {
        String referencia = UUID.randomUUID().toString().substring(0, 8);
        LOG.error("Error inesperado (ref. {})", referencia, error);
        ProblemDetail problema = problema(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INESPERADO",
            "Error inesperado (ref. " + referencia + ").");
        problema.setProperty("referencia", referencia);
        return problema;
    }

    public static ProblemDetail problema(HttpStatus estado, String codigo, String mensaje) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, mensaje);
        problema.setTitle(estado.getReasonPhrase());
        problema.setProperty("codigo", codigo);
        return problema;
    }
}
