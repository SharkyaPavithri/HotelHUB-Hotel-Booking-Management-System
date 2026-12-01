package com.hotelhub.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotelhub.common.ApiResponse;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.boot.web.servlet.error.ErrorController;

import java.io.IOException;
import java.io.InputStream;

@Controller
public class AppErrorController implements ErrorController {

    private final ObjectMapper json;

    public AppErrorController(ObjectMapper json) {
        this.json = json;
    }

    @RequestMapping("/error")
    public void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Object raw = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = raw == null ? 500 : Integer.parseInt(raw.toString());
        Object uri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String path = uri == null ? "" : uri.toString();
        if (path.contains("/api/") || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json")
                && (request.getHeader("Accept").contains("text/html") == false))) {
            response.setStatus(status);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            String message = status == 404 ? "That page was not found." : "Something went wrong. Please try again.";
            json.writeValue(response.getOutputStream(), ApiResponse.fail(message));
            return;
        }
        response.setStatus(status);
        response.setContentType("text/html;charset=UTF-8");
        String page = status == 404 ? "static/html/not-found.html" : "static/html/error.html";
        ClassPathResource resource = new ClassPathResource(page);
        try (InputStream in = resource.getInputStream()) {
            in.transferTo(response.getOutputStream());
        }
    }
}
