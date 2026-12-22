package com.fieldsync.common.error;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Translates exceptions into RFC 9457 problem responses with a stable {@code code}
 * property and UTC timestamp. Framework MVC exceptions (404, 405, 415, validation,
 * message conversion, ...) are handled by {@link ResponseEntityExceptionHandler};
 * this class extends those responses with the application error code.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	private final Clock clock;

	public ApiExceptionHandler(Clock clock) {
		this.clock = clock;
	}

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ProblemDetail> handleApiException(ApiException ex, HttpServletRequest request) {
		ErrorCode code = ex.getCode();
		ProblemDetail problem = createProblem(HttpStatus.valueOf(code.getStatus().value()), code, ex.getMessage(),
				request.getRequestURI(), List.of());
		return ResponseEntity.status(code.getStatus())
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
			.map(ApiExceptionHandler::fieldError)
			.toList();
		ProblemDetail problem = createProblem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
				"Request validation failed.", path(request), errors);
		return ResponseEntity.status(HttpStatus.BAD_REQUEST)
			.headers(headers)
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(problem);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		HttpStatus status = HttpStatus.resolve(statusCode.value());
		if (status == null) {
			status = HttpStatus.INTERNAL_SERVER_ERROR;
		}
		ErrorCode code = ErrorCode.forStatus(status);

		ProblemDetail problem;
		if (body instanceof ProblemDetail existing) {
			problem = existing;
			problem.setStatus(status);
			if (problem.getTitle() == null) {
				problem.setTitle(code.getTitle());
			}
			if (problem.getInstance() == null) {
				problem.setInstance(URI.create(path(request)));
			}
			decorate(problem, code);
		}
		else {
			String detail = (ex.getMessage() != null && !ex.getMessage().isBlank()) ? ex.getMessage()
					: code.getTitle();
			problem = createProblem(status, code, detail, path(request), List.of());
		}

		return ResponseEntity.status(status)
			.headers(headers)
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(problem);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
		// Log the cause for operators, but never expose internal messages to clients.
		log.error("Unhandled exception while processing {} {}", request.getMethod(), request.getRequestURI(), ex);
		ProblemDetail problem = createProblem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
				"An unexpected error occurred.", request.getRequestURI(), List.of());
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
			.contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.body(problem);
	}

	private ProblemDetail createProblem(HttpStatus status, ErrorCode code, String detail, String path,
			List<Map<String, String>> errors) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setTitle(code.getTitle());
		problem.setInstance(URI.create(path));
		decorate(problem, code);
		if (!errors.isEmpty()) {
			problem.setProperty("errors", errors);
		}
		return problem;
	}

	private void decorate(ProblemDetail problem, ErrorCode code) {
		problem.setProperty("code", code.name());
		problem.setProperty("timestamp", clock.instant());
	}

	private static String path(WebRequest request) {
		return request.getDescription(false).replaceFirst("^uri=", "");
	}

	private static Map<String, String> fieldError(FieldError error) {
		String message = (error.getDefaultMessage() != null) ? error.getDefaultMessage() : "Invalid value";
		return Map.of("field", error.getField(), "message", message);
	}

}
