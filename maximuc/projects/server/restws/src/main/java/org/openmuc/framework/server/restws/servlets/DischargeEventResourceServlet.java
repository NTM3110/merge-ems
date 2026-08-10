package org.openmuc.framework.server.restws.servlets;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmuc.framework.lib.rest1.ToJson;
import org.openmuc.framework.lib.rest1.domain.model.DischargeEvent;
import org.openmuc.framework.lib.rest1.domain.model.DischargeSample;
import org.openmuc.framework.lib.rest1.service.impl.DischargeServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DischargeEventResourceServlet extends GenericServlet {
    private static final Logger logger = LoggerFactory.getLogger(DischargeEventResourceServlet.class);
    public static final DischargeServiceImpl dischargeService = new DischargeServiceImpl();

    @Override
    public void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("application/json");
        String[] pathAndQueryString = checkIfItIsACorrectRest(request, response, logger);
        if (pathAndQueryString == null) {
            return;
        }

        ToJson json = new ToJson();
        String[] pathInfoArray = ServletLib.getPathInfoArray(pathAndQueryString[ServletLib.PATH_ARRAY_NR]);
        try {
            if (pathInfoArray.length > 0 && pathInfoArray[0].replace("/", "").equals("samples")) {
                Long id = Long.parseLong(required(request, "id"));
                List<DischargeSample> samples = dischargeService.getSamples(id);
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResult("Discharge samples", json);
                json.addObjectList("data", samples);
            }
            else {
                List<DischargeEvent> events = dischargeService.getEvents();
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResult("Discharge events", json);
                json.addObjectList("data", events);
            }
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
        String[] pathInfoArray = ServletLib.getPathInfoArray(pathAndQueryString[ServletLib.PATH_ARRAY_NR]);
        try {
            if (pathInfoArray.length == 0) {
                throw new IllegalArgumentException("Invalid discharge event request");
            }
            String action = pathInfoArray[0].replace("/", "");
            if ("create".equals(action)) {
                String strId = required(request, "strId");
                String startTimeStr = required(request, "startTime");
                String currentStr = request.getParameter("current");
                String automaticModeStr = request.getParameter("automaticMode");
                String automaticStartCurrentStr = request.getParameter("automaticStartCurrentA");
                String eventType = request.getParameter("eventType");
                String baselineCapacitySource = request.getParameter("baselineCapacitySource");
                Double current = currentStr == null || currentStr.isEmpty() ? null : Double.parseDouble(currentStr);
                Boolean automaticMode = automaticModeStr == null ? Boolean.FALSE : Boolean.parseBoolean(automaticModeStr);
                Double automaticStartCurrentA = automaticStartCurrentStr == null || automaticStartCurrentStr.isEmpty()
                        ? null
                        : Double.parseDouble(automaticStartCurrentStr);
                LocalDateTime startTime = LocalDateTime.ofInstant(Instant.parse(startTimeStr), ZoneId.of("Asia/Ho_Chi_Minh"));
                DischargeEvent event = dischargeService.createEvent(strId, startTime, current, true, automaticMode,
                        automaticStartCurrentA, eventType, baselineCapacitySource);
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResult("Discharge event created", json);
                json.addObject(event);
            }
            else if ("stop".equals(action)) {
                Long id = Long.parseLong(required(request, "id"));
                dischargeService.stopEvent(id);
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResultNull("Discharge event stopped", json);
            }
            else if ("activate-baseline".equals(action)) {
                String strId = required(request, "strId");
                Long id = Long.parseLong(required(request, "id"));
                dischargeService.activateBaseline(strId, id);
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResultNull("Baseline activated", json);
            }
            else if ("delete".equals(action)) {
                Long id = Long.parseLong(required(request, "id"));
                dischargeService.deleteEvent(id);
                response.setStatus(HttpServletResponse.SC_OK);
                CommonResponse.toSuccessResultNull("Discharge event deleted", json);
            }
            else {
                throw new IllegalArgumentException("Invalid discharge event action: " + action);
            }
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
        return value;
    }
}
