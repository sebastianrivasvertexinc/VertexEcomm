package com.salesmanager.shop.store.api.exception;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.servlet.autoconfigure.MultipartProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;

@Order(Ordered.HIGHEST_PRECEDENCE)
@ControllerAdvice
public class FileUploadExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(FileUploadExceptionAdvice.class);
    private final MultipartProperties limits;

    public FileUploadExceptionAdvice(MultipartProperties limits) {
        this.limits = limits;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object handleFileException(MaxUploadSizeExceededException exception, HttpServletRequest request) {
        log.debug("Rejected oversized multipart upload to {}", request.getRequestURI(), exception);
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        if (path.startsWith("/admin/") && accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)) {
            ModelAndView page = new ModelAndView("error/admin_upload_too_large");
            page.setStatus(HttpStatus.PAYLOAD_TOO_LARGE);
            page.addObject("uploadFileLimit", limits.getMaxFileSize());
            page.addObject("uploadRequestLimit", limits.getMaxRequestSize());
            return page;
        }

        ErrorEntity error = new ErrorEntity();
        error.setMessage(exception.getMessage());
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).contentType(MediaType.APPLICATION_JSON).body(error);
    }
}
