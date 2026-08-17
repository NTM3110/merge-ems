package org.openmuc.framework.server.restws.servlets;

import java.io.IOException;
import java.io.Reader;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmuc.framework.lib.rest1.ToJson;
import org.openmuc.framework.lib.rest1.domain.model.LatestValue;
import org.openmuc.framework.lib.rest1.sql.LatestValueRepoImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class RebootServlet extends GenericServlet {

    private static final Logger logger = LoggerFactory.getLogger(RebootServlet.class);

    @Override
    public void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("application/json");
        ToJson json = new ToJson();

        try {
            if (!isAuthorized(request)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                CommonResponse.toExceptionResult("Invalid reboot credentials.", json);
                sendJson(json, response);
                return;
            }

            logger.info("Reboot request received. Executing 'sudo reboot'...");
            Runtime.getRuntime().exec("sudo reboot");
            
            response.setStatus(HttpServletResponse.SC_OK);
            CommonResponse.toSuccessResult("Reboot command issued.", json);

        } catch (Exception e) {
            logger.error("Error executing reboot command", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            CommonResponse.toExceptionResult(e.getMessage(), json);
        }

        sendJson(json, response);
    }

    private boolean isAuthorized(HttpServletRequest request) {
        try (Reader reader = request.getReader()) {
            JsonObject body = JsonParser.parseReader(reader).getAsJsonObject();
            String username = getString(body, "username");
            String password = getString(body, "password");
            if (isBlank(username) || isBlank(password)) {
                return false;
            }

            LatestValue storedUsername = LatestValueRepoImpl.findLatestValueByChannelId("account_1_username");
            LatestValue storedPassword = LatestValueRepoImpl.findLatestValueByChannelId("account_1_password");
            return storedUsername != null
                    && storedPassword != null
                    && username.equals(storedUsername.getValueString())
                    && password.equals(storedPassword.getValueString());
        } catch (Exception e) {
            logger.warn("Rejected reboot request because credentials could not be parsed or verified: {}", e.toString());
            return false;
        }
    }

    private String getString(JsonObject body, String key) {
        return body.has(key) && !body.get(key).isJsonNull() ? body.get(key).getAsString() : null;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
