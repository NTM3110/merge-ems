package org.openmuc.framework.server.restws.servlets;

import java.io.IOException;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmuc.framework.lib.rest1.ToJson;
import org.openmuc.framework.lib.rest1.domain.model.DischargeCalibrationConfig;
import org.openmuc.framework.lib.rest1.service.impl.DischargeServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeCalibrationConfigResourceServlet extends GenericServlet {
    private static final Logger logger = LoggerFactory.getLogger(DischargeCalibrationConfigResourceServlet.class);
    private static final DischargeServiceImpl dischargeService = DischargeEventResourceServlet.dischargeService;

    @Override
    public void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("application/json");
        String[] pathAndQueryString = checkIfItIsACorrectRest(request, response, logger);
        if (pathAndQueryString == null) {
            return;
        }

        ToJson json = new ToJson();
        try {
            DischargeCalibrationConfig config = dischargeService.getConfig();
            response.setStatus(HttpServletResponse.SC_OK);
            CommonResponse.toSuccessResult("Discharge calibration config", json);
            json.addObject(config);
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            CommonResponse.toExceptionResult(e.getMessage(), json);
        }
        sendJson(json, response);
    }

    @Override
    public void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("application/json");
        String[] pathAndQueryString = checkIfItIsACorrectRest(request, response, logger);
        if (pathAndQueryString == null) {
            return;
        }

        ToJson json = new ToJson();
        try {
            String direction = required(request, "dischargeCurrentDirection");
            Boolean automaticMode = optionalBoolean(request, "automaticMode", true);
            Double startCurrent = Double.parseDouble(required(request, "automaticStartCurrentA"));
            Double stopCurrent = Double.parseDouble(required(request, "automaticStopCurrentA"));
            Integer sampleIntervalSeconds = Integer.parseInt(required(request, "sampleIntervalSeconds"));
            Double timeScaleFactor = Double.parseDouble(required(request, "timeScaleFactor"));
            Integer invalidSampleLimit = Integer.parseInt(required(request, "invalidSampleLimit"));
            Integer risingVoltageSampleLimit = Integer.parseInt(required(request, "risingVoltageSampleLimit"));
            DischargeCalibrationConfig config = dischargeService.saveConfig(direction, automaticMode, startCurrent,
                    stopCurrent, sampleIntervalSeconds, timeScaleFactor, invalidSampleLimit, risingVoltageSampleLimit);
            response.setStatus(HttpServletResponse.SC_OK);
            CommonResponse.toSuccessResult("Discharge calibration config saved", json);
            json.addObject(config);
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            CommonResponse.toExceptionResult(e.getMessage(), json);
        }
        sendJson(json, response);
    }

    private static String required(HttpServletRequest request, String name) {
        String value = request.getParameter(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required parameter: " + name);
        }
        return value.trim();
    }

    private static Boolean optionalBoolean(HttpServletRequest request, String name, boolean defaultValue) {
        String value = request.getParameter(name);
        return value == null || value.trim().isEmpty() ? defaultValue : Boolean.parseBoolean(value);
    }
}
