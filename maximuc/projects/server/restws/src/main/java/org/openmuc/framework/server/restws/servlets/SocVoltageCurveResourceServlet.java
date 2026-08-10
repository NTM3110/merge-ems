package org.openmuc.framework.server.restws.servlets;

import java.io.IOException;
import java.util.List;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.openmuc.framework.lib.rest1.ToJson;
import org.openmuc.framework.lib.rest1.domain.model.SocVoltageCurvePoint;
import org.openmuc.framework.lib.rest1.service.impl.DischargeServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SocVoltageCurveResourceServlet extends GenericServlet {
    private static final Logger logger = LoggerFactory.getLogger(SocVoltageCurveResourceServlet.class);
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
            String strId = required(request, "strId");
            List<SocVoltageCurvePoint> curve = dischargeService.getCurve(strId);
            response.setStatus(HttpServletResponse.SC_OK);
            CommonResponse.toSuccessResult("SoC voltage curve", json);
            json.addObjectList("data", curve);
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
            if (pathInfoArray.length == 0 || !pathInfoArray[0].replace("/", "").equals("promote")) {
                throw new IllegalArgumentException("Invalid curve action");
            }
            String strId = required(request, "strId");
            Long sourceEventId = Long.parseLong(required(request, "sourceEventId"));
            dischargeService.promoteCurve(strId, sourceEventId);
            response.setStatus(HttpServletResponse.SC_OK);
            CommonResponse.toSuccessResultNull("Curve promoted", json);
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
